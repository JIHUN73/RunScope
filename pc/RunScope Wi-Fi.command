#!/bin/bash
set -eu
umask 077
cd "$(dirname "$0")"
py="$HOME/Library/Application Support/RunScopeLocal/venv/bin/python"
if [ ! -x "$py" ]; then
  py="$(command -v python3.13 || true)"
  for candidate in /Library/Frameworks/Python.framework/Versions/3.13/bin/python3.13 /opt/homebrew/bin/python3.13 /opt/homebrew/opt/python@3.13/bin/python3.13; do
    if [ -z "$py" ] && [ -x "$candidate" ]; then py="$candidate"; fi
  done
fi
if [ -z "$py" ]; then echo 'Apple Silicon용 Python 3.13을 설치하세요.'; exit 1; fi
exec "$py" -I -B -X utf8 -u local/launch_usb.py --wifi "$@"
