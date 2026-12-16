@echo off
chcp 65001 >nul
cd /d "%~dp0"
if not exist out mkdir out
javac -encoding UTF-8 -d out src\chickenfarm\*.java src\chickenfarm\gui\*.java
if errorlevel 1 (
  echo Derleme hatasi. JDK kurulu ve PATH'te mi?
  pause
  exit /b 1
)
java -Dfile.encoding=UTF-8 -cp out chickenfarm.Main %*
pause
