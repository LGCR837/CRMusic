@echo off
setlocal

set SDK_DIR=D:\AndroidEnv\android-sdk
set ANT_DIR=D:\AndroidEnv\eclipse\plugins\org.apache.ant_1.8.4.v201303080030\bin
set JAVA_HOME=D:\AndroidEnv\Java\jdk8u514-b01

set PATH=%JAVA_HOME%\bin;%ANT_DIR%;%SDK_DIR%\platform-tools;%SDK_DIR%\tools;%PATH%

echo ========================================
echo  CRMusic Legacy Build Script
echo ========================================
echo.
echo SDK:   %SDK_DIR%
echo ANT:   %ANT_DIR%
echo JAVA:  %JAVA_HOME%
echo.

if not exist "%SDK_DIR%\tools\android.bat" (
    echo [ERROR] android.bat not found at %SDK_DIR%\tools\
    pause
    exit /b 1
)

if not exist "%ANT_DIR%\ant.bat" (
    echo [ERROR] ant.bat not found at %ANT_DIR%
    pause
    exit /b 1
)

if not exist "build.xml" (
    echo [INFO] Generating build.xml...
    call "%SDK_DIR%\tools\android.bat" update project -p . -t android-34 -v
    if %ERRORLEVEL% neq 0 (
        echo [ERROR] Failed to generate build.xml
        pause
        exit /b 1
    )
    echo       build.xml generated.
    echo.
)

echo [BUILD] Compiling debug APK...
call "%ANT_DIR%\ant.bat" -Dneed.javac.fork=true debug

if %ERRORLEVEL% neq 0 (
    echo.
    echo [ERROR] Build failed!
    pause
    exit /b 1
)

echo.
echo [OK] Build successful!
echo APK: bin\MainActivity-debug.apk
echo.
pause
