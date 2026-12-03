@echo off
cd /d "%~dp0"
rem Step 2: open a customer (the server must be running). Run it again for more customers.
if not exist out (
    echo Please start run-server.bat first, it builds the project.
    pause
    exit /b 1
)
java -cp "out;lib\*" bank.client.BankClient
pause
