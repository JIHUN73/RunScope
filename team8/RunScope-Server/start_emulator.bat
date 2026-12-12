@echo off
cd /d "%~dp0"
".venv\Scripts\python.exe" emulator_server.py
if errorlevel 1 pause
