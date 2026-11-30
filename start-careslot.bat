@echo off
setlocal

cd /d "%~dp0"

rem 1. Verify Docker is installed and running
docker info >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Docker is not running or not installed.
    echo Please start Docker Desktop (or WSL Docker service) and try again.
    pause
    exit /b 1
)

rem 2. Build and start CareSlot backend & frontend containers
echo Starting CareSlot containers...
docker compose up --build -d
if errorlevel 1 (
    echo [ERROR] Failed to start CareSlot containers.
    pause
    exit /b 1
)

rem 3. Wait briefly and open the web app in browser
ping 127.0.0.1 -n 5 >nul
start "" "http://localhost:5173"

echo CareSlot is running at http://localhost:5173
echo Run stop-careslot.bat (or "docker compose down") when you are done.
pause
endlocal
