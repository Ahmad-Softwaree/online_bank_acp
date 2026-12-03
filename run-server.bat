@echo off
cd /d "%~dp0"
rem Step 1: build and start the bank server (leave this window open).
call "%~dp0build.bat"
if errorlevel 1 (
    pause
    exit /b 1
)
java -cp "out;lib\*" bank.server.BankServer
pause
