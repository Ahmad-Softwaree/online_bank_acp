@echo off
cd /d "%~dp0"
rem Compiles the whole project into the "out" folder.
if not exist out mkdir out
javac -d out -cp "lib\*" src\bank\model\*.java src\bank\exception\*.java src\bank\database\*.java src\bank\service\*.java src\bank\server\*.java src\bank\client\*.java
if errorlevel 1 (
    echo Compilation failed.
    exit /b 1
)
echo Build OK.
