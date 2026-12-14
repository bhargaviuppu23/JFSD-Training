@echo off
setlocal enabledelayedexpansion

echo === Compiling ChennaiRideApp (Java 17) ===
if not exist out mkdir out

dir /s /b src\*.java > sources.txt
javac --release 17 -encoding UTF-8 -d out @sources.txt
if errorlevel 1 (
    del sources.txt
    echo Compilation FAILED.
    exit /b 1
)
del sources.txt

echo Compilation SUCCEEDED.
echo.
echo === Running ChennaiRideApp (12 Simulated-Day Scenarios) ===
java -Dfile.encoding=UTF-8 -cp out com.ridehailing.app.ChennaiRideApp
if errorlevel 1 exit /b 1

echo.
echo === Running SelfCheck ===
java -Dfile.encoding=UTF-8 -cp out com.ridehailing.check.SelfCheck
if errorlevel 1 exit /b 1

endlocal
