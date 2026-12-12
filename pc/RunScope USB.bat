@echo off
setlocal
pushd "%~dp0" || exit /b 1
set "PY=%LOCALAPPDATA%\RunScopeLocal\venv\Scripts\python.exe"
if exist "%PY%" goto run
where py.exe >nul 2>&1
if not errorlevel 1 (
  py -3.13 -I -B -X utf8 -u local\launch_usb.py %*
  goto done
)
set "PY=%LOCALAPPDATA%\Programs\Python\Python313\python.exe"
if not exist "%PY%" set "PY=python.exe"
:run
"%PY%" -I -B -X utf8 -u local\launch_usb.py %*
:done
set "STATUS=%ERRORLEVEL%"
popd
if not "%STATUS%"=="0" (
  echo RunScope USB: check Python 3.13 x64, Android Platform-Tools and Git for Windows.
  pause
)
exit /b %STATUS%
