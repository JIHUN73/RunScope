@echo off
setlocal
cd /d "%~dp0"
chcp 65001 >nul
py -3.13 -V >nul 2>&1
if errorlevel 1 (
    python -X utf8 team.py folder
) else (
    py -3.13 -X utf8 team.py folder
)
if errorlevel 1 (
    echo Check Python 3.13 and README.md
    pause
    exit /b 1
)
