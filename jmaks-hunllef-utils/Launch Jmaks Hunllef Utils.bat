@echo off
cd /d "%~dp0"

set PLUGINS_DIR=%USERPROFILE%\.runelite\plugins
set ATTACK_COUNTER=%~dp0

echo Building Jmaks Hunllef Utils...
call gradlew.bat shadowJar
if %errorlevel% neq 0 (
    echo.
    echo Jmaks Hunllef Utils build failed! Check the output above.
    pause
    exit /b 1
)

echo.
echo Copying plugin to RuneLite...
copy /Y "%ATTACK_COUNTER%build\libs\attack-counter-1.0-SNAPSHOT-all.jar" "%PLUGINS_DIR%\"

echo.
echo Launching RuneLite with Jmaks Hunllef Utils...
REM Use attack-counter JAR as launcher - RuneLite ignores JARs in plugins folder that aren't on the Plugin Hub
java -ea -jar "%ATTACK_COUNTER%build\libs\attack-counter-1.0-SNAPSHOT-all.jar" %*
if %errorlevel% neq 0 (
    echo.
    echo Launch failed with error code %errorlevel%
    pause
    exit /b 1
)
