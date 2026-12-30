@echo off
rem Tat Oracle Java Card Simulator (the ao mat het du lieu, giong tat JCIDE).
taskkill /IM jcsw.exe /F >nul 2>&1 && echo Da tat simulator. || echo Simulator khong chay.
timeout /t 2 >nul
