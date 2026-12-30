@echo off
chcp 65001 >nul
set "JAVA_HOME=C:\Users\Administrator\AppData\Roaming\.minecraft\runtime\java-runtime-delta"
set "PATH=%JAVA_HOME%\bin;%PATH%"
cd /d "%~dp0"
echo [MobArena] 正在后台启动本地开发练习服 (127.0.0.1:25566)...
start "MobArena Dev Server" cmd /k "py -3.11 -B play.py server --accept-eula --restore-checkpoint"
timeout /t 12 /nobreak >nul
echo [MobArena] 正在启动开发客户端 (ArenaTester)...
start "MobArena Dev Client" cmd /c "py -3.11 -B play.py client"
