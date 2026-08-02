@echo off
setlocal

set "JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-21.0.5.11-hotspot"
set "PATH=%JAVA_HOME%\bin;%PATH%"

if "%~1"=="" (
  echo Usage: run-sonar.cmd service-folder sonar-token
  echo Example: run-sonar.cmd api-gateway squ_xxx
  exit /b 1
)

if "%~2"=="" (
  echo Missing sonar token.
  echo Usage: run-sonar.cmd service-folder sonar-token
  exit /b 1
)

set "SERVICE_DIR=%~1"
set "SONAR_TOKEN=%~2"

if not exist "%SERVICE_DIR%\mvnw.cmd" (
  echo mvnw.cmd not found in %SERVICE_DIR%
  exit /b 1
)

pushd "%SERVICE_DIR%"
call mvnw.cmd clean verify sonar:sonar "-Dsonar.host.url=http://localhost:9000" "-Dsonar.login=%SONAR_TOKEN%"
set "EXIT_CODE=%ERRORLEVEL%"
popd

exit /b %EXIT_CODE%
