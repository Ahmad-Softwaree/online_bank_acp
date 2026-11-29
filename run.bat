@echo off
rem Compiles the project into the "out" folder and runs it.
rem lib\* adds the MySQL driver (Connector/J) so JDBC can connect.
if not exist out mkdir out
javac -d out src\Main.java src\bank\model\*.java src\bank\exception\*.java src\bank\database\*.java src\bank\service\*.java src\bank\ui\*.java
if errorlevel 1 (
    echo Compilation failed.
    pause
    exit /b 1
)
java -cp "out;lib\*" Main
pause
