"""Adds GET /v1/lana/gold to the running Lana server. Backs up first, checks after, rolls back by itself on failure.
Usage: python3 install.py [install|remove]. Needs lana_gold.py next to it. Prints no secrets."""
import json
import os
import re
import shutil
import subprocess
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

UNIT = 'lana-api'
BEGIN, END = '# LANA-GOLD BEGIN', '# LANA-GOLD END'
BLOCK = f'''

{BEGIN}
try:
    from lana_gold import create_router as _lana_gold_router
    app.include_router(_lana_gold_router())
    app.router.routes.insert(0, app.router.routes.pop())
except Exception as _lana_gold_error:
    print('LANA-GOLD disabled:', type(_lana_gold_error).__name__)
{END}
'''


def show(name):
    return subprocess.run(['systemctl', 'show', UNIT, '-p', name, '--value'], capture_output=True, text=True, check=True).stdout.strip()


def locate():
    start = show('ExecStart')
    app_dir = re.search(r'--app-dir[ =](\S+)', start)
    port = re.search(r'--port[ =](\d+)', start)
    python = re.search(r'path=(\S+)', start)
    if not (app_dir and port and python):
        raise SystemExit('СТОП: не понял, как запускается сервер. Ничего не изменено.')
    folder = (Path(show('WorkingDirectory')) / app_dir.group(1)).resolve()
    target = folder / 'lana_api.py'
    if not target.is_file():
        raise SystemExit('СТОП: не нашёл lana_api.py. Ничего не изменено.')
    return target, int(port.group(1)), python.group(1)


def status(port, path, token=None):
    request = urllib.request.Request(f'http://127.0.0.1:{port}{path}', headers={'Authorization': 'Bearer ' + token} if token else {})
    try:
        with urllib.request.urlopen(request, timeout=8) as response:
            return response.status, response.read(200_000)
    except urllib.error.HTTPError as error:
        return error.code, b''
    except OSError:
        return 0, b''


def wait_up(port):
    for _ in range(40):
        code, body = status(port, '/openapi.json')
        if code == 200:
            return set(json.loads(body).get('paths', {}))
        time.sleep(1)
    return set()


def restart():
    return subprocess.run(['sudo', '-n', 'systemctl', 'restart', UNIT]).returncode == 0


def server_token():
    """Only for the local self-check; never printed."""
    try:
        raw = Path(f"/proc/{show('MainPID')}/environ").read_bytes()
        return dict(x.split(b'=', 1) for x in raw.split(b'\0') if b'=' in x).get(b'LANA_BACKEND_TOKEN', b'').decode()
    except (OSError, ValueError):
        return ''


def strip(text):
    return re.sub(r'\n*' + re.escape(BEGIN) + r'.*?' + re.escape(END) + r'\n?', '\n', text, flags=re.S)


def tunnel():
    code, body = status(20241, '/quicktunnel')
    try:
        host = json.loads(body).get('hostname', '')
    except ValueError:
        host = ''
    return 'временный адрес, меняется после перезапуска' if host else 'постоянный адрес или не определён'


def main(mode):
    target, port, python = locate()
    before = wait_up(port)
    if not before:
        raise SystemExit('СТОП: сервер Ланы не отвечает. Ничего не изменено.')
    if subprocess.run(['sudo', '-n', 'true']).returncode:
        raise SystemExit('СТОП: нет права перезапустить сервер. Ничего не изменено.')
    original = target.read_bytes()
    text = strip(original.decode('utf-8'))
    module = target.with_name('lana_gold.py')
    if mode == 'install':
        text = text.rstrip('\n') + BLOCK
    backup = target.with_name(f'lana_api.py.before-gold-{int(time.time())}')
    shutil.copy2(target, backup)
    if mode == 'install':
        shutil.copyfile(Path(__file__).with_name('lana_gold.py'), module)
        module.chmod(0o644)
    temporary = target.with_name('lana_api.py.new')
    temporary.write_text(text, encoding='utf-8')
    shutil.copymode(target, temporary)
    try:
        subprocess.run([python, '-m', 'py_compile', str(temporary)], check=True)
        os.replace(temporary, target)
        ok = restart()
        after = wait_up(port) if ok else set()
        problem = None
        if not after:
            problem = 'сервер не поднялся'
        elif not (before - {'/v1/lana/gold'}) <= after:
            problem = 'пропала старая функция'
        elif mode == 'install':
            if '/v1/lana/gold' not in after or status(port, '/v1/lana/gold')[0] != 401:
                problem = 'мост не открылся или не защищён'
            else:
                token = server_token()
                if token:
                    code, body = status(port, '/v1/lana/gold', token)
                    if code != 200 or json.loads(body).get('schema') != 'lana.gold.v2':
                        problem = 'мост не отдаёт данные'
                    else:
                        deals = json.loads(body).get('trades', {}).get('opened_total', '?')
                        print('Мост отвечает. Сделок видно:', deals)
                else:
                    print('Мост открыт и защищён ключом. Данные проверим с планшета.')
        if problem:
            raise RuntimeError(problem)
    except Exception as error:
        shutil.copy2(backup, target)
        temporary.unlink(missing_ok=True)
        restart()
        print('Вернул как было. Причина:', error if isinstance(error, RuntimeError) else type(error).__name__)
        print('Сервер Ланы работает:', 'да' if wait_up(port) else 'НЕТ, пришли снимок')
        raise SystemExit(1)
    print('Туннель:', tunnel())
    print('== ГОТОВО' if mode == 'install' else '== УБРАНО')


if __name__ == '__main__':
    main(sys.argv[1] if sys.argv[1:] in (['install'], ['remove']) else 'install')
