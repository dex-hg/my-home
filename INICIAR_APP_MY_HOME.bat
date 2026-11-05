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

set "PUERTO_MYHOME=8080"
if defined MYHOME_PUERTO set "PUERTO_MYHOME=%MYHOME_PUERTO%"
powershell -NoProfile -Command "if ($env:PUERTO_MYHOME -notmatch '^\d{1,5}$' -or [int]$env:PUERTO_MYHOME -lt 1 -or [int]$env:PUERTO_MYHOME -gt 65535) { exit 2 }; if (Get-NetTCPConnection -State Listen -LocalPort ([int]$env:PUERTO_MYHOME) -ErrorAction SilentlyContinue) { exit 1 }; exit 0"
if errorlevel 2 (
    echo [ERROR] Configura MYHOME_PUERTO con un puerto valido.
    pause
    exit /b 1
)
if errorlevel 1 (
    echo [ERROR] El puerto %PUERTO_MYHOME% esta ocupado. Deten tu servidor anterior o elige MYHOME_PUERTO.
    echo No se cerraron procesos de otras aplicaciones.
    pause
    exit /b 1
)

if not defined JAVA_HOME for /d %%i in ("C:\Program Files\Java\jdk-21*") do set "JAVA_HOME=%%~i"
if not defined JAVA_HOME for /d %%i in ("C:\Program Files\Eclipse Adoptium\jdk-21*") do set "JAVA_HOME=%%~i"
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
echo  - En esta laptop abre: http://localhost:%PUERTO_MYHOME%
if /I "%MYHOME_DIRECCION%"=="0.0.0.0" if defined LOCAL_IP (
    echo  - Para que tu companero interactue al mismo tiempo desde su laptop o celular
    echo    ^(conectados al mismo Wi-Fi^), dile que abra en su navegador:
    echo    http://%LOCAL_IP%:%PUERTO_MYHOME%
)
echo ----------------------------------------------------------------------------
echo Espera unos segundos, el navegador se abrira automaticamente...
echo.
rem Abre la URL indicada cuando Spring confirme el arranque.
call "%MVN_BIN%" spring-boot:run
echo.
echo El servidor se ha detenido.
pause
