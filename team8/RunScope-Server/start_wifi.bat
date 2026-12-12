@echo off
cd /d "%~dp0"
".venv\Scripts\python.exe" wifi.py
if errorlevel 1 pause
