@echo off
setlocal
title Plataforma Web My Home - San Juan de Lurigancho
cd /d "%~dp0"

if not exist "pom.xml" (
    echo [ERROR] No se encontro pom.xml junto al iniciador.
    echo Extrae el proyecto completo y abre este archivo desde su carpeta.
    pause
    exit /b 1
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
if not defined JAVA_HOME (
    echo [ERROR] No se encontro JDK 21. Configura JAVA_HOME con su directorio.
    pause
    exit /b 1
)
powershell -NoProfile -Command "$ErrorActionPreference='Stop'; try { if (!(Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin\javac.exe'))) { exit 1 }; $linea=Get-Content -LiteralPath (Join-Path $env:JAVA_HOME 'release') | Where-Object { $_ -like 'JAVA_VERSION=*' } | Select-Object -First 1; $versionJdk=($linea -split '=',2)[1].Trim([char]34); if ($versionJdk -notmatch '^21([.+-]|$)') { exit 1 }; exit 0 } catch { exit 1 }"
if errorlevel 1 (
    echo [ERROR] JAVA_HOME debe apuntar a JDK 21 e incluir javac.
    pause
    exit /b 1
)
set "PATH=%JAVA_HOME%\bin;%PATH%"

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
    echo [ERROR] No se encontro Maven en el sistema.
    echo Puedes ejecutar el proyecto abriendo Apache NetBeans y presionando F6.
    echo.
    pause
    exit /b 1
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
echo Espera a que Spring confirme el arranque antes de abrir la URL indicada.
echo.
rem Abre la URL indicada cuando Spring confirme el arranque.
call "%MVN_BIN%" spring-boot:run
set "RESULTADO_MYHOME=%ERRORLEVEL%"
echo.
if "%RESULTADO_MYHOME%"=="0" (
    echo El servidor se ha detenido.
) else (
    echo [ERROR] My Home termino con el codigo %RESULTADO_MYHOME%.
    echo Revisa el error de Spring y la seccion "Resolver problemas de arranque" de README.md.
)
pause
exit /b %RESULTADO_MYHOME%
