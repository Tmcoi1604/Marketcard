@echo off
rem Mot cu bam: khoi dong the ao + nap applet + build va mo phan mem quay (khong can NetBeans).
setlocal
call "%~dp0env.bat" || (pause & exit /b 1)
set "PATH=%JAVA_HOME%\bin;%PATH%"
call "%~dp03-khoi-dong-the-ao.bat" nopause || exit /b 1
cd /d "%~dp0..\host"
call build.bat || (pause & exit /b 1)
start "MarketCard" cmd /c run.bat
