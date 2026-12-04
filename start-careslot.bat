@echo off
setlocal

set "ROOT=%~dp0"
cd /d "%ROOT%"

for /f "tokens=1,2 delims=," %%P in ('powershell -NoProfile -ExecutionPolicy Bypass -File "%ROOT%scripts\select-careslot-ports.ps1"') do (
    set "CARESLOT_PORT=%%P"
    set "CARESLOT_FRONTEND_PORT=%%Q"
)
if not defined CARESLOT_PORT (
    echo [ERROR] Could not select free CareSlot ports.
    pause
    exit /b 1
)
set "PORT=%CARESLOT_PORT%"
set "VITE_API_URL=http://localhost:%CARESLOT_PORT%/api"

rem Prefer the full Docker Compose stack when Docker Desktop is running.
if "%CARESLOT_PORT%"=="8080" if "%CARESLOT_FRONTEND_PORT%"=="5173" docker info >nul 2>&1
if "%CARESLOT_PORT%"=="8080" if "%CARESLOT_FRONTEND_PORT%"=="5173" if not errorlevel 1 (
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

echo Starting Java and Vite with API port %CARESLOT_PORT% and frontend port %CARESLOT_FRONTEND_PORT%.
if not defined JAVA_HOME set "JAVA_HOME=C:\Program Files\Java\jdk1.8.0_102"
set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
set "JAVAC_EXE=%JAVA_HOME%\bin\javac.exe"
set "NODE_EXE=C:\Program Files\nodejs\node.exe"

if not exist "%JAVAC_EXE%" (
    where javac.exe >nul 2>nul
    if errorlevel 1 (
        echo A JDK 8 or newer was not found. Set JAVA_HOME or add javac to PATH.
        pause
        exit /b 1
    )
    set "JAVAC_EXE=javac.exe"
)
if not exist "%JAVA_EXE%" (
    where java.exe >nul 2>nul
    if errorlevel 1 (
        echo A Java runtime was not found. Set JAVA_HOME or add java to PATH.
        pause
        exit /b 1
    )
    set "JAVA_EXE=java.exe"
)
if not exist "%NODE_EXE%" (
    where node.exe >nul 2>nul
    if errorlevel 1 (
        echo Node.js was not found. Install Node.js or add node to PATH.
        pause
        exit /b 1
    )
    set "NODE_EXE=node.exe"
)
if not exist "%ROOT%frontend\node_modules" (
    echo Frontend dependencies are missing.
    echo Run this once in the frontend folder:
    echo npm install --cache .npm-cache
    pause
    exit /b 1
)

pushd "%ROOT%backend"
if not exist out mkdir out
type nul > sources.txt
for /r src %%F in (*.java) do echo "%%F" >> sources.txt
"%JAVAC_EXE%" -d out @sources.txt
set "COMPILE_RESULT=%ERRORLEVEL%"
del sources.txt
if not "%COMPILE_RESULT%"=="0" (
    echo Java compilation failed.
    popd
    pause
    exit /b 1
)
popd

set "CARESLOT_STORE=%ROOT%backend\data\careslot-store.json"
start "CareSlot Java Backend" /D "%ROOT%backend" "%JAVA_EXE%" -cp out app.scheduler.Main
start "CareSlot React Frontend" /D "%ROOT%frontend" "%NODE_EXE%" node_modules\vite\bin\vite.js --port %CARESLOT_FRONTEND_PORT% --strictPort
ping 127.0.0.1 -n 6 >nul
start "" "http://localhost:%CARESLOT_FRONTEND_PORT%"
endlocal
