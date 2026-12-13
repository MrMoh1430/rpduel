@echo off
title Qalaa Craft Server Setup
REM ============================================================
REM  Qalaa Craft server setup
REM  Needs Java 17 installed (adoptium.net -> Temurin 17)
REM ============================================================
cd /d "%~dp0"
set FORGE=1.20.1-47.3.0
where java >nul 2>nul || (echo Java 17 is required: https://adoptium.net & pause & exit /b 1)

if not exist "run.bat" (
  echo Downloading Forge server %FORGE%...
  powershell -NoProfile -Command "[Net.ServicePointManager]::SecurityProtocol='Tls12'; $ProgressPreference='SilentlyContinue'; Invoke-WebRequest 'https://maven.minecraftforge.net/net/minecraftforge/forge/%FORGE%/forge-%FORGE%-installer.jar' -OutFile 'forge-installer.jar' -UseBasicParsing"
  java -jar forge-installer.jar --installServer
  del forge-installer.jar
)
if not exist "mods" mkdir mods
echo Downloading the Qalaa Craft mod...
powershell -NoProfile -Command "[Net.ServicePointManager]::SecurityProtocol='Tls12'; $ProgressPreference='SilentlyContinue'; Invoke-WebRequest 'https://github.com/MrMoh1430/rpduel/releases/download/latest/rpduel-1.0.0.jar' -OutFile 'mods\rpduel-1.0.0.jar' -UseBasicParsing"
echo eula=true> eula.txt
if not exist "server.properties" (
  (
    echo motd=Qalaa Craft - War of the Shards
    echo online-mode=true
    echo pvp=true
    echo difficulty=normal
    echo max-players=30
    echo spawn-protection=0
  ) > server.properties
)
echo.
echo Done. Start the server with run.bat
echo Then in the console:  op YOUR_NAME
pause
