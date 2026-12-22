#!/usr/bin/env bash
# CI only: real uvicorn + fake systemctl/sudo.
set -euo pipefail
R=$(cd "$(dirname "$0")/.." && pwd); W=$(mktemp -d); export W HOME=$W/home PY=$(command -v python3)
mkdir -p "$W/bin" "$W/backend/project/backend" "$HOME"
printf '#!/bin/bash\n[ "$1" = -n ] && shift\n[ "$1" = true ] && exit 0\nexec "$@"\n' > "$W/bin/sudo"
cat > "$W/bin/systemctl" <<'S'
#!/bin/bash
case "$1 $4" in
 "show ExecStart") ;; "show WorkingDirectory") ;; "show MainPID") ;; esac
if [ "$1" = show ]; then case "$4" in
 ExecStart) echo "{ path=$PY ; argv[]=$PY -m uvicorn lana_api:app --app-dir project/backend --host 127.0.0.1 --port 8765 ; }";;
 WorkingDirectory) echo "$W/backend";; MainPID) cat "$W/pid";; esac; exit; fi
[ -f "$W/pid" ] && kill "$(cat "$W/pid")" 2>/dev/null; sleep 1
cd "$W/backend"; LANA_BACKEND_TOKEN=0123456789012345678901234567890123456789 nohup "$PY" -m uvicorn lana_api:app --app-dir project/backend --host 127.0.0.1 --port 8765 >>"$W/log" 2>&1 & echo $! > "$W/pid"
S
sed -i 's/case "\$1 \$4" in/case x in/; s/case "\$4" in/case "$4" in/' "$W/bin/systemctl"; chmod +x "$W/bin/"*; export PATH=$W/bin:$PATH
A=$W/backend/project/backend/lana_api.py
cat > "$A" <<'P'
from fastapi import FastAPI
app = FastAPI()
@app.get('/v1/lana/speech/status')
def s(): return {}
@app.api_route('/{full_path:path}', methods=['GET', 'POST'])
def rest(full_path: str): return {'catch': full_path}
P
cp "$A" "$W/original"
systemctl restart lana-api; sleep 3
python3 "$R/install.py" install | tee "$W/out"; grep -q 'ГОТОВО' "$W/out"; grep -q 'Мост отвечает' "$W/out"
python3 "$R/install.py" install | grep -q 'ГОТОВО'; test "$(grep -c 'LANA-GOLD BEGIN' "$A")" = 1
curl -s http://127.0.0.1:8765/other | grep -q catch
python3 "$R/install.py" remove | grep -q 'УБРАНО'; ! grep -q LANA-GOLD "$A"
# broken module: must roll back and keep the server alive
cp -r "$R" "$W/bad"; echo 'raise RuntimeError()' > "$W/bad/lana_gold.py"; cp "$A" "$W/clean"
if python3 "$W/bad/install.py" install > "$W/out2"; then exit 1; fi
cat "$W/out2"; grep -q 'Вернул как было' "$W/out2"; grep -q 'работает: да' "$W/out2"; cmp "$A" "$W/clean"
kill "$(cat "$W/pid")"; echo INTEGRATION_OK
