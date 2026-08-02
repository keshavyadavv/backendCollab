@echo off
setlocal

set "PORT=8091"
set "JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-21.0.5.11-hotspot"
set "PATH=%JAVA_HOME%\bin;%PATH%"

for /f "tokens=5" %%P in ('netstat -ano ^| findstr :%PORT% ^| findstr LISTENING') do (
  echo Stopping process on port %PORT%: %%P
  taskkill /PID %%P /F >nul 2>&1
)

timeout /t 2 /nobreak >nul

pushd "api-gateway"
call mvnw.cmd spring-boot:run
set "EXIT_CODE=%ERRORLEVEL%"
popd

exit /b %EXIT_CODE%
