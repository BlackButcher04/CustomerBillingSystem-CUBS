@echo off
rem CUBS diagnostic - run this when the application will not start.
rem It uses the runtime that shipped with the install, prints what it finds, and keeps the
rem console open so the error can be read or photographed.
setlocal
cd /d "%~dp0"

echo ============================================================
echo  CUBS diagnostic
echo  %DATE% %TIME%
echo  folder: %~dp0
echo ============================================================
echo.

set "JAVA=%~dp0runtime\bin\java.exe"
set "JAR=%~dp0app\cubs.jar"
set "CFG=%~dp0app\CUBS.cfg"

echo launcher      : %~dp0CUBS.exe
if exist "%~dp0CUBS.exe" (echo                   present) else (echo                   MISSING)

echo runtime java  : %JAVA%
if exist "%JAVA%" (echo                   present) else (echo                   MISSING - the install is incomplete)

echo application   : %JAR%
if exist "%JAR%" (echo                   present) else (echo                   MISSING - the install is incomplete)

echo.
if exist "%CFG%" (
    echo recorded version:
    findstr /b "java-options" "%CFG%"
)

echo.
echo runtime file count:
dir /b /s "%~dp0runtime" 2>nul | find /c /v "" 

echo.
echo ------------------------------------------------------------
echo  Starting the application with the console attached.
echo  Close the application window to end this diagnostic.
echo ------------------------------------------------------------
echo.

if not exist "%JAVA%" goto :done
if not exist "%JAR%" goto :done

"%JAVA%" -jar "%JAR%"
echo.
echo application exit code: %ERRORLEVEL%

:done
echo.
echo Diagnostic finished. Press any key to close this window.
pause >nul
