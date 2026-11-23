@echo off
chcp 65001 >nul
where py >nul 2>nul
if errorlevel 1 (
    python -X utf8 "%~dp0start.py" server %*
) else (
    py -3 -X utf8 "%~dp0start.py" server %*
)
set "playtestExit=%errorlevel%"
if not "%playtestExit%"=="0" pause
exit /b %playtestExit%
