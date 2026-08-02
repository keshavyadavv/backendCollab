@echo off
setlocal

set "JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-21.0.5.11-hotspot"
set "PATH=%JAVA_HOME%\bin;%PATH%"

for /f "tokens=5" %%a in ('netstat -ano ^| findstr :7086 ^| findstr LISTENING') do (
  taskkill /PID %%a /F >nul 2>&1
)

cd /d "%~dp0executionservice"
call .\mvnw.cmd package -DskipTests
start "executionservice" cmd /k "java -jar target\executionservice-0.0.1-SNAPSHOT.jar --spring.devtools.restart.enabled=false"
