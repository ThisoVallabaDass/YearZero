@echo off
setlocal
title YearZero - USB connection
pushd "%~dp0"
if errorlevel 1 exit /b 1
python.exe -B "tools\connect_phone.py"
set "result=%errorlevel%"
popd
echo.
pause
exit /b %result%
