@echo off
cd /d "%~dp0"

set HUNLLEF_HELPER=%~dp0hunllef-helper
set JMAKS=%~dp0jmaks-hunllef-utils

echo Building Hunllef Helper...
cd /d "%HUNLLEF_HELPER%"
call gradlew.bat jar
if %errorlevel% neq 0 (
    echo.
    echo Hunllef Helper build failed! Check the output above.
    pause
    exit /b 1
)

echo.
echo Building Jmaks Hunllef Utils (with Hunllef Helper)...
cd /d "%JMAKS%"
call gradlew.bat shadowJar
if %errorlevel% neq 0 (
    echo.
    echo Jmaks Hunllef Utils build failed! Check the output above.
    pause
    exit /b 1
)

echo.
echo Launching RuneLite with both plugins...
for %%f in ("%JMAKS%\build\libs\*-all.jar") do (
    java -ea -jar "%%f" %*
    goto :launched
)
echo No shadow JAR found in %JMAKS%\build\libs\
pause
exit /b 1

:launched
if %errorlevel% neq 0 (
    echo.
    echo Launch failed with error code %errorlevel%
    pause
    exit /b 1
)
