@echo off
setlocal

set "ROOT=%~dp0"
cd /d "%ROOT%"

if not defined PORT set "PORT=8080"
if not defined CARESLOT_FRONTEND_PORT set "CARESLOT_FRONTEND_PORT=5173"
set "VITE_API_URL=http://localhost:%PORT%/api"

for %%P in (%PORT% %CARESLOT_FRONTEND_PORT%) do (
    netstat -ano -p tcp | findstr /R /C:":%%P .*LISTENING" >nul
    if not errorlevel 1 (
        echo [ERROR] Port %%P is already in use. Set PORT or CARESLOT_FRONTEND_PORT to a free port.
        pause
        exit /b 1
    )
)

rem Prefer Docker Compose when using its configured default ports.
if "%PORT%"=="8080" if "%CARESLOT_FRONTEND_PORT%"=="5173" docker info >nul 2>&1
if "%PORT%"=="8080" if "%CARESLOT_FRONTEND_PORT%"=="5173" if not errorlevel 1 (
    echo Starting CareSlot with Docker Compose...
    docker compose up --build -d
    if errorlevel 1 (
        echo [ERROR] Docker Compose could not start CareSlot.
        pause
        exit /b 1
    )
    ping 127.0.0.1 -n 5 >nul
    start "" "http://localhost:5173"
    echo CareSlot is running at http://localhost:5173
    echo Run stop-careslot.bat or "docker compose down" when finished.
    pause
    exit /b 0
)

echo Starting Java and Vite with API port %PORT% and frontend port %CARESLOT_FRONTEND_PORT%.
if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\javac.exe" set "JAVAC_EXE=%JAVA_HOME%\bin\javac.exe"
    if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
)
if not defined JAVAC_EXE (
    where javac.exe >nul 2>nul
    if errorlevel 1 (
        echo A JDK 8 or newer was not found. Set JAVA_HOME or add javac to PATH.
        pause
        exit /b 1
    )
    set "JAVAC_EXE=javac.exe"
)
if not defined JAVA_EXE (
    where java.exe >nul 2>nul
    if errorlevel 1 (
        echo A Java runtime was not found. Set JAVA_HOME or add java to PATH.
        pause
        exit /b 1
    )
    set "JAVA_EXE=java.exe"
)
where node.exe >nul 2>nul
if errorlevel 1 (
    echo Node.js was not found. Install Node.js or add node to PATH.
    pause
    exit /b 1
)
where npm.cmd >nul 2>nul
if errorlevel 1 (
    echo npm was not found. Install Node.js with npm or add npm to PATH.
    pause
    exit /b 1
)

if not exist "%ROOT%frontend\node_modules" (
    echo Installing frontend dependencies...
    pushd "%ROOT%frontend"
    call npm install --cache .npm-cache
    if errorlevel 1 goto npm_failed
    popd
)

pushd "%ROOT%backend"
if not exist out mkdir out
if errorlevel 1 (
    echo Could not create backend\out.
    popd
    pause
    exit /b 1
)
if exist out\raw-sources.txt del /q out\raw-sources.txt
if exist out\sources.txt del /q out\sources.txt
dir /s /b src\main\java\*.java > out\raw-sources.txt
if errorlevel 1 (
    echo Could not find Java sources under backend\src\main\java.
    popd
    pause
    exit /b 1
)
setlocal EnableDelayedExpansion
(for /f "usebackq delims=" %%F in ("out\raw-sources.txt") do (
    set "SOURCE=%%F"
    set "SOURCE=!SOURCE:%CD%\=!"
    set "SOURCE=!SOURCE:\=/!"
    echo "!SOURCE!"
)) > out\sources.txt
endlocal
if errorlevel 1 (
    echo Could not create the Java compiler source list.
    popd
    pause
    exit /b 1
)
"%JAVAC_EXE%" -d out @out\sources.txt
set "COMPILE_RESULT=%ERRORLEVEL%"
del /q out\raw-sources.txt out\sources.txt
if not "%COMPILE_RESULT%"=="0" (
    echo Java compilation failed.
    popd
    pause
    exit /b 1
)
popd

set "CARESLOT_STORE=%ROOT%backend\data\careslot-store.json"
start "CareSlot Java Backend" /D "%ROOT%backend" "%JAVA_EXE%" -cp out app.scheduler.Main
if errorlevel 1 (
    echo Could not start the Java backend. Verify port %PORT% is available.
    pause
    exit /b 1
)
start "CareSlot React Frontend" /D "%ROOT%frontend" node.exe node_modules\vite\bin\vite.js --port %CARESLOT_FRONTEND_PORT% --strictPort
if errorlevel 1 (
    echo Could not start the Vite frontend.
    pause
    exit /b 1
)
ping 127.0.0.1 -n 6 >nul
start "" "http://localhost:%CARESLOT_FRONTEND_PORT%"
echo CareSlot is running at http://localhost:%CARESLOT_FRONTEND_PORT%
echo API: http://localhost:%PORT%/api
echo Run stop-careslot.bat or "docker compose down" when finished.
pause
endlocal
exit /b 0

:npm_failed
popd
echo Frontend dependency installation failed.
pause
exit /b 1
