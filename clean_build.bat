@echo off
setlocal

set JAVA_HOME=D:\AndroidEnv\Java\jdk8u514-b01
set PATH=%JAVA_HOME%\bin;D:\AndroidEnv\eclipse\plugins\org.apache.ant_1.8.4.v201303080030\bin;%PATH%

echo [0/3] Cleaning bin...
taskkill /F /IM java.exe >nul 2>&1
taskkill /F /IM adb.exe >nul 2>&1
timeout /t 1 /nobreak >nul

if exist "bin" (
    rmdir /s /q bin >nul 2>&1
    timeout /t 1 /nobreak >nul
)
if exist "bin" (
    echo       bin locked, skipping clean (incremental build)
) else (
    echo       bin cleaned
)
echo.

echo [1/3] Building...
call ant debug

if %ERRORLEVEL% NEQ 0 (
    echo.
    echo BUILD FAILED
    pause
    exit /b 1
)

echo.
echo BUILD SUCCESSFUL
deploy.bat
