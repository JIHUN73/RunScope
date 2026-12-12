#!/bin/bash
set -eu
cd "$(dirname "$0")"

if [[ "$(uname -s)" != Darwin ]]; then
  echo "이 스크립트는 macOS에서 실행하세요."
  exit 1
fi

export PATH="/Library/Frameworks/Python.framework/Versions/3.13/bin:/opt/homebrew/bin:$PATH"
if ! command -v python3.13 >/dev/null; then
  echo "Tkinter가 포함된 Apple Silicon용 Python 3.13을 설치하세요. README.md 참고"
  exit 1
fi

case "${1:-}" in
  setup|start|check|folder) exec python3.13 -X utf8 team.py "$1" ;;
  *) echo "사용법: bash team-macos.sh {check|setup|start|folder}"; exit 2 ;;
esac
