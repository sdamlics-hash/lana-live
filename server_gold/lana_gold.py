"""Read-only GOLD status for Lana. Reads files the bot already writes; never trades, never writes to the bot's folders.
Usage: python3 lana_gold.py check"""
import json
import re
import sys
import time
from datetime import datetime
from pathlib import Path
from zoneinfo import ZoneInfo

SCHEMA = 'lana.gold.v2'
REPORT = '.local/state/gold12-role-watch/report.json'
BARS = '.local/state/gold12-broker-m1/bars.json'
HISTORY = 'gold12_close_notify_v1/broker_history.json'
KEY_FILE = '.config/lana-gold/key.sha256'
MAX_BYTES = 5_000_000
TZ = ZoneInfo('Europe/Berlin')


def load(path):
    if path.stat().st_size > MAX_BYTES:
        raise ValueError('file too large')
    return json.loads(path.read_text(encoding='utf-8'))


def number(value):
    """int64 fields arrive as strings from protobuf JSON."""
    try:
        return float(value)
    except (TypeError, ValueError):
        return None


def seconds(value):
    value = number(value)
    if value is None:
        return None
    return value / 1000 if value > 1e11 else value


def last_price(raw):
    bars = raw
    if isinstance(raw, dict):
        bars = next((raw[k] for k in ('bars', 'candles', 'm1', 'data', 'rows') if isinstance(raw.get(k), list)), None)
    if not isinstance(bars, list) or not bars:
        return None
    bar = bars[-1]
    if isinstance(bar, dict):
        price = next((number(bar[k]) for k in ('close', 'c', 'Close') if k in bar), None)
    elif isinstance(bar, list) and len(bar) >= 5:
        price = number(bar[4])
    else:
        price = None
    return round(price, 2) if price and 100 < price < 100000 else None


def close_detail(deal):
    return deal.get('closePositionDetail') or deal.get('close_position_detail')


def net_result(deal):
    """Broker's own numbers: gross + swap + commission of the closing deal, scaled by moneyDigits."""
    detail = close_detail(deal)
    if not isinstance(detail, dict):
        return None
    digits = number(detail.get('moneyDigits', deal.get('moneyDigits', 2)))
    gross = number(detail.get('grossProfit'))
    if gross is None or digits is None or not 0 <= digits <= 8:
        return None
    total = gross + (number(detail.get('swap', 0)) or 0) + (number(detail.get('commission', 0)) or 0)
    return total / 10 ** int(digits)


def trades(raw, now):
    histories = raw.get('histories') or {}
    attempts = [a for a in raw.get('attempts') or [] if isinstance(a, dict)]
    today = datetime.fromtimestamp(now, TZ).date()
    day = lambda ts: ts is not None and datetime.fromtimestamp(ts, TZ).date() == today
    results, still_open, unknown = [], 0, 0
    for deals in histories.values():
        deals = [d for d in deals if isinstance(d, dict)] if isinstance(deals, list) else []
        closing = [d for d in deals if close_detail(d)]
        if not closing:
            still_open += 1
            continue
        nets = [net_result(d) for d in closing]
        if any(n is None for n in nets):
            unknown += 1
            continue
        ended = max((seconds(d.get('executionTimestamp') or d.get('createTimestamp')) or 0) for d in closing)
        results.append((ended, sum(nets)))
    opened = sorted(((seconds(a.get('opened_at_ms') or a.get('time')) or 0, a) for a in attempts), key=lambda x: x[0])
    value = {
        'captured_at': int(seconds(raw.get('captured_at_ms')) or 0),
        'currency': str(raw.get('currency', ''))[:3],
        'demo_only': bool(attempts) and all(a.get('mode') == 'DEMO_ONLY' for a in attempts),
        'opened_total': len(attempts),
        'opened_today': sum(day(ts) for ts, _ in opened),
        'closed_total': len(results), 'open_now': still_open, 'unreadable': unknown,
        'wins': sum(n > 0 for _, n in results), 'losses': sum(n < 0 for _, n in results),
        'net_total': round(sum(n for _, n in results), 2),
        'closed_today': sum(day(ts) for ts, _ in results),
        'net_today': round(sum(n for ts, n in results if day(ts)), 2),
    }
    if opened:
        ts, last = opened[-1]
        value['last'] = {'side': str(last.get('side'))[:4], 'opened_at': int(ts), 'price': number(last.get('filled_price'))}
    if results:
        ts, net = max(results)
        value['last_closed'] = {'closed_at': int(ts), 'net': round(net, 2)}
    return value


def build(home, now=None):
    now = time.time() if now is None else now
    out = {'schema': SCHEMA, 'now': int(now), 'read_only': True}
    try:
        report = load(home / REPORT)
        core = report['v26']
        out['roles'] = {str(k)[:20]: str(v.get('status'))[:20] for k, v in core['roles'].items()}
        out['report_at'] = int(report['generated_at_utc_s'])
        out['decision'] = str(core.get('decision'))[:40]
        out['candidate'] = core.get('candidate') is not None
        out['real_enabled'] = core.get('real_enabled') is not False
        out['bar_at'] = int(report['market']['last_closed_m1_ts'])
    except Exception as error:
        out['report_error'] = type(error).__name__
    try:
        out['price'] = last_price(load(home / BARS))
    except Exception as error:
        out['price_error'] = type(error).__name__
    try:
        out['trades'] = trades(load(home / HISTORY), now)
    except Exception as error:
        out['trades_error'] = type(error).__name__
    return out


def create_router(home=None, token=None):
    import hashlib
    import hmac
    import os
    from fastapi import APIRouter, Header, HTTPException, Response
    token = os.environ.get('LANA_BACKEND_TOKEN', '') if token is None else token
    root = Path.home() if home is None else home

    def allowed(header):
        given = header[7:] if header.startswith('Bearer ') else ''
        if len(given) < 32:
            return False
        if len(token) >= 32 and hmac.compare_digest(given.encode(), token.encode()):
            return True
        # The tablet's own GOLD key: read-only, the server knows only its SHA-256.
        try:
            stored = (root / KEY_FILE).read_text().strip()
        except OSError:
            return False
        return len(stored) == 64 and hmac.compare_digest(hashlib.sha256(given.encode()).hexdigest(), stored)
    router = APIRouter()

    @router.get('/v1/lana/gold')
    def gold(authorization: str = Header(default='')):
        if not allowed(authorization):
            raise HTTPException(401, 'authentication required')
        return Response(json.dumps(build(root)), media_type='application/json', headers={'Cache-Control': 'no-store'})
    return router


def shape(value, depth=0):
    if isinstance(value, dict):
        return '{' + ', '.join(re.sub(r'\d{6,}', '#', str(k)) + (':' + shape(v, depth + 1) if isinstance(v, (dict, list)) and depth < 1 else '') for k, v in list(value.items())[:22]) + '}'
    if isinstance(value, list):
        return '[%d] ' % len(value) + (shape(value[-1], depth + 1) if value else '')
    return type(value).__name__


def check(home):
    import subprocess
    print('== ЧТО УВИДИТ ЛАНА')
    result = build(home)
    print(json.dumps(result, ensure_ascii=False))
    print('== УСТРОЙСТВО')
    try:
        print('bars:', shape(load(home / BARS))[:300])
        deals = [d for v in load(home / HISTORY)['histories'].values() for d in v]
        closing = [d for d in deals if close_detail(d)]
        print('deals:', len(deals), 'closing:', len(closing))
        print('deal:', shape((closing or deals)[-1])[:700])
    except Exception as error:
        print(type(error).__name__)
    print('== API')
    found = [p for p in home.rglob('lana_api.py') if 'site-packages' not in p.parts]
    for p in found[:6]:
        text = p.read_text(errors='replace')
        print(p, len(text), 'speech' if 'speech' in text else '')
    unit = subprocess.run(['systemctl', 'show', 'lana-api', '-p', 'ExecStart', '--value'], capture_output=True, text=True).stdout
    argv = re.search(r'argv\[\]=(.*?) ;', unit)
    print('start:', re.sub(r'\S{40,}', lambda m: m.group() if '/' in m.group() else '***', argv.group(1))[:300] if argv else '?')
    print('== КОНЕЦ')


if __name__ == '__main__' and sys.argv[1:] == ['check']:
    check(Path.home())
