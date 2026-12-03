@echo off
cd /d "%~dp0"
rem Starts many customers at once (the server must be running).
rem Optional: run-simulation.bat <customers> <operationsEach>
if not exist out (
    echo Please start run-server.bat first, it builds the project.
    pause
    exit /b 1
)
java -cp "out;lib\*" bank.client.ClientSimulator %*
pause
