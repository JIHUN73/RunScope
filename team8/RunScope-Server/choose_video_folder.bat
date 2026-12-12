@echo off
cd /d "%~dp0"
".venv\Scripts\python.exe" -m app.pc
if errorlevel 1 pause
