@echo off
cd /d "%~dp0"
rem One command to run everything:
rem   1. builds the project
rem   2. starts the bank server in its own window
rem   3. opens a customer (client) in this window
rem For more customers, run run-client.bat in other windows.
call "%~dp0build.bat"
if errorlevel 1 (
    pause
    exit /b 1
)

start "Bank Server" cmd /c "java -cp out;lib\* bank.server.BankServer & pause"

echo Waiting for the server to start...
set tries=0
:wait
powershell -NoProfile -Command "try { (New-Object Net.Sockets.TcpClient('localhost',5000)).Close(); exit 0 } catch { exit 1 }"
if not errorlevel 1 goto ready
set /a tries+=1
if %tries% geq 20 (
    echo The server did not start. Look at the "Bank Server" window for the reason.
    pause
    exit /b 1
)
timeout /t 1 /nobreak >nul
goto wait

:ready
java -cp "out;lib\*" bank.client.BankClient
echo.
echo The server is still running in the "Bank Server" window. Close that window to stop it.
