@echo off
REM ==============================================================================
REM Chicha tu Minecraft — Arranque Paper 26.3 para Windows
REM ==============================================================================
setlocal
cd /d "%~dp0"

if "%JVM_MEM%"=="" set JVM_MEM=-Xms2G -Xmx4G
if "%JAVA_BIN%"=="" set JAVA_BIN=java

if not exist "paper-26.3.jar" (
    echo [ERROR] No se encontro paper-26.3.jar en server-local\.
    echo         Descarga Paper 26.3 o copia el paquete de JARs externos (ver CONTRIBUTING.md).
    pause
    exit /b 1
)

:loop
echo [run_server] Iniciando Paper 26.3...
"%JAVA_BIN%" %JVM_MEM% -XX:+UseZGC -jar paper-26.3.jar --nogui

if "%NO_AUTO_RESTART%"=="1" goto end
echo [run_server] Servidor detenido. Reiniciando en 5 segundos (Ctrl+C para cancelar)...
timeout /t 5 /nobreak >nul
goto loop

:end
endlocal
