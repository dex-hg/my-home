@echo off
setlocal EnableExtensions DisableDelayedExpansion
title My Home - San Juan de Lurigancho

pushd "%~dp0" || (
    echo [ERROR] No se pudo abrir la carpeta del proyecto.
    pause
    exit /b 1
)

if not exist "pom.xml" (
    echo [ERROR] Falta pom.xml. Extrae el proyecto completo antes de iniciarlo.
    popd
    pause
    exit /b 1
)
if not exist "mvnw.cmd" (
    echo [ERROR] Falta mvnw.cmd. Extrae el proyecto completo antes de iniciarlo.
    popd
    pause
    exit /b 1
)

echo Iniciando My Home. La direccion predeterminada es http://127.0.0.1:8080
echo Espera a que Spring confirme el puerto de arranque.
call ".\mvnw.cmd" spring-boot:run
set "RESULTADO_MYHOME=%ERRORLEVEL%"
popd

if not "%RESULTADO_MYHOME%"=="0" (
    echo [ERROR] My Home termino con el codigo %RESULTADO_MYHOME%.
    echo Revisa el error anterior y la seccion de arranque de README.md.
    pause
)
exit /b %RESULTADO_MYHOME%
