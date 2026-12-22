@echo off
setlocal
echo =========================================
echo   Cloud Rasoi 2.0 - Local Launcher (Win)
echo =========================================

if not defined JAVA_HOME (
  if exist "C:\Program Files\Java\jdk-25" (
    set "JAVA_HOME=C:\Program Files\Java\jdk-25"
  )
)

echo [1/2] Starting Spring Boot backend on http://127.0.0.1:8080 (profile: local)...
start "Cloud Rasoi Backend" cmd /k "cd /d \"%~dp0backend\" && set SPRING_PROFILES_ACTIVE=local && mvnw.cmd -o spring-boot:run"

echo [2/2] Starting Vite frontend on http://localhost:5173 ...
start "Cloud Rasoi Frontend" cmd /k "cd /d \"%~dp0frontend\" && npm run dev -- --host localhost --port 5173 --strictPort"

echo.
echo Cloud Rasoi 2.0 is launching!
echo   Storefront:    http://localhost:5173/
echo   Browse Food:   http://localhost:5173/explore
echo   Kitchen Board: http://localhost:5173/operations/kitchen
echo   Dispatch:      http://localhost:5173/operations/dispatch
echo   Readiness:     http://localhost:8080/actuator/health/readiness
echo   Demo accounts: .local\demo-accounts.json
endlocal
