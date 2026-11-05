@echo off
title Plataforma Web My Home - San Juan de Lurigancho
cd /d "%~dp0"

if not exist "pom.xml" (
    echo ============================================================================
    echo  [ERROR] ESTAS EJECUTANDO EL ARCHIVO DESDE ADENTRO DEL .ZIP SIN EXTRAERLO
    echo  Por favor, haz clic derecho al archivo .ZIP y elige "Extraer todo..."
    echo  antes de abrir INICIAR_APP_MY_HOME.bat
    echo ============================================================================
    pause
    exit /b
)

echo ============================================================================
echo   INICIANDO PLATAFORMA WEB "MY HOME" - SAN JUAN DE LURIGANCHO
echo   IMPORTANTE: NO CIERRES ESTA VENTANA MIENTRAS USES LA PAGINA WEB
echo ============================================================================
echo.

taskkill /F /IM java.exe /T >nul 2>nul
for /f "tokens=5" %%a in ('netstat -aon ^| findstr ":8080 " ^| findstr "LISTENING"') do (
    taskkill /F /PID %%a /T >nul 2>nul
)
timeout /t 1 /nobreak >nul

for /d %%i in ("C:\Program Files\Java\jdk*") do set "JAVA_HOME=%%~i"
for /d %%i in ("C:\Program Files\Eclipse Adoptium\jdk*") do set "JAVA_HOME=%%~i"
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"

set "MVN_BIN="
for /f "delims=" %%M in ('where mvn.cmd 2^>nul') do (
    if not defined MVN_BIN set "MVN_BIN=%%~M"
)

if not defined MVN_BIN (
    for /d %%D in ("%APPDATA%\apache-maven*") do (
        if exist "%%~D\bin\mvn.cmd" set "MVN_BIN=%%~D\bin\mvn.cmd"
    )
)
if not defined MVN_BIN (
    for /d %%D in ("C:\Program Files\NetBeans*") do (
        if exist "%%~D\java\maven\bin\mvn.cmd" set "MVN_BIN=%%~D\java\maven\bin\mvn.cmd"
    )
)
if not defined MVN_BIN (
    for /d %%D in ("C:\Program Files\Apache NetBeans*") do (
        if exist "%%~D\java\maven\bin\mvn.cmd" set "MVN_BIN=%%~D\java\maven\bin\mvn.cmd"
    )
)

if not defined MVN_BIN (
    echo [AVISO] No se encontro Maven en el sistema.
    echo Puedes ejecutar el proyecto abriendo Apache NetBeans y presionando F6.
    echo.
    pause
    exit /b
)

set "LOCAL_IP="
for /f "tokens=2 delims=:" %%I in ('ipconfig ^| findstr /C:"IPv4"') do (
    for /f "tokens=* delims= " %%A in ("%%I") do (
        if not defined LOCAL_IP set "LOCAL_IP=%%A"
    )
)

echo Usando Maven: "%MVN_BIN%"
echo ----------------------------------------------------------------------------
echo  - En esta laptop abre: http://localhost:8080
if defined LOCAL_IP (
    echo  - Para que tu companero interactue al mismo tiempo desde su laptop o celular
    echo    ^(conectados al mismo Wi-Fi^), dile que abra en su navegador:
    echo    http://%LOCAL_IP%:8080
)
echo ----------------------------------------------------------------------------
echo Espera unos segundos, el navegador se abrira automaticamente...
echo.
start "" cmd /c "timeout /t 9 >nul & start http://localhost:8080"
call "%MVN_BIN%" spring-boot:run
echo.
echo El servidor se ha detenido.
pause
