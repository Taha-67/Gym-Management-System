@echo off
setlocal
pushd "%~dp0"
if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\javac.exe" goto run
)
where javac.exe >nul 2>nul
if errorlevel 1 (
    echo Set JAVA_HOME to a JDK 21 installation or put JDK 21 on PATH.
    pause
    popd
    exit /b 1
)
set "JAVA_HOME="
:run
call "%~dp0mvnw.cmd" -q javafx:run
set "RESULT=%ERRORLEVEL%"
if not "%RESULT%"=="0" pause
popd
exit /b %RESULT%
