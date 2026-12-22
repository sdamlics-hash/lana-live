import json, sys, tempfile, unittest
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import lana_gold as g

NOW = 1797951400
def deal(ts, gross=None, **kw):
    d = {'dealId': '1', 'positionId': '9', 'createTimestamp': str(ts * 1000), 'executionTimestamp': str(ts * 1000), 'moneyDigits': 2}
    if gross is not None: d['closePositionDetail'] = {'grossProfit': str(gross), 'swap': '-3', 'commission': '-20', 'moneyDigits': 2, 'balance': '1000000'}
    return d
HIST = {'schema': 'GOLD12_BROKER_HISTORY_CAPTURE_V1', 'captured_at_ms': NOW * 1000, 'currency': 'EUR',
    'attempts': [{'mode': 'DEMO_ONLY', 'side': 'SELL', 'opened_at_ms': 1797505171576, 'filled_price': 3676.17, 'deal_id': 123456789},
                 {'mode': 'DEMO_ONLY', 'side': 'BUY', 'opened_at_ms': (NOW - 600) * 1000, 'filled_price': 3600.0}],
    'histories': {'1': [deal(1797505171), deal(1797505400, 523)], '2': [deal(NOW - 600), deal(NOW - 300, -480)], '3': [deal(NOW - 100)]}}
REPORT = {'generated_at_utc_s': NOW - 20, 'market': {'last_closed_m1_ts': NOW - 60}, 'v26': {'decision': 'NO_TRADE', 'candidate': None, 'real_enabled': False,
    'roles': {'Entry': {'status': 'AWAITING', 'reason': 'x', 'evidence': {'token': 'SECRET'}}, 'Flow': {'status': 'PASS'}}}}

class T(unittest.TestCase):
    def home(self, **files):
        root = Path(tempfile.mkdtemp())
        for path, value in ((g.REPORT, REPORT), (g.BARS, {'bars': [{'ts': 1, 'close': 3601.234}]}), (g.HISTORY, HIST)):
            (root / path).parent.mkdir(parents=True, exist_ok=True); (root / path).write_text(json.dumps(value))
        return root
    def test_full(self):
        r = g.build(self.home(), NOW); t = r['trades']
        self.assertEqual((t['closed_total'], t['open_now'], t['wins'], t['losses']), (2, 1, 1, 1))
        self.assertEqual((t['net_total'], t['net_today'], t['closed_today'], t['opened_today']), (-0.03, -5.03, 1, 1))
        self.assertEqual((r['price'], r['decision'], r['real_enabled'], t['last']['side']), (3601.23, 'NO_TRADE', False, 'BUY'))
        text = json.dumps(r)
        for secret in ('SECRET', '123456789', 'balance'): self.assertNotIn(secret, text)
    def test_missing_files_are_reported(self):
        r = g.build(Path(tempfile.mkdtemp()), NOW)
        self.assertEqual(r['trades_error'], 'FileNotFoundError'); self.assertNotIn('decision', r)
    def test_unknown_money_is_not_guessed(self):
        h = json.loads(json.dumps(HIST)); del h['histories']['1'][1]['closePositionDetail']['grossProfit']
        t = g.trades(h, NOW); self.assertEqual((t['unreadable'], t['closed_total']), (1, 1))
    def test_real_unknown_is_not_called_off(self):
        self.assertIsNone(g.last_price({'x': 1})); self.assertEqual(g.last_price([[1, 2, 3, 4, 3600.5]]), 3600.5)
if __name__ == '__main__': unittest.main()
