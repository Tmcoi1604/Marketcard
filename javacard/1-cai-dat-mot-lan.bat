@echo off
rem =====================================================================
rem  CAI DAT MOT LAN (can quyen Administrator - Windows se hoi UAC)
rem   - Dat bien moi truong JC_HOME_SIMULATOR / JC_HOME_TOOLS
rem   - Nap khoa SCP03 + Global PIN vao simulator (Configurator)
rem   - Cai driver PC/SC "Oracle Java Card PCSC Reader 0"
rem   - Build file CAP + client nap applet
rem =====================================================================
net session >nul 2>&1
if errorlevel 1 (
    echo Dang xin quyen Administrator...
    powershell -NoProfile -Command "Start-Process -Verb RunAs -FilePath '%~f0'"
    exit /b
)
setlocal
call "%~dp0env.bat" || goto fail
cd /d "%~dp0"

echo.
echo [1/4] Bien moi truong
setx JC_HOME_SIMULATOR "%JC_HOME_SIMULATOR%" >nul
setx JC_HOME_TOOLS "%JC_HOME_TOOLS%" >nul
echo     JC_HOME_SIMULATOR=%JC_HOME_SIMULATOR%
echo     JC_HOME_TOOLS=%JC_HOME_TOOLS%

echo.
echo [2/4] Khoa SCP03 cho simulator
tasklist /FI "IMAGENAME eq jcsw.exe" | find /I "jcsw.exe" >nul && (
    echo     Simulator dang chay - tat no truoc khi cau hinh...
    taskkill /IM jcsw.exe /F >nul
    timeout /t 2 >nul
)
"%JAVA_HOME%\bin\java" -jar "%JC_HOME_SIMULATOR%\tools\Configurator.jar" -binary "%JC_HOME_SIMULATOR%\runtime\bin\jcsw.exe" -force ^
 -SCP-keyset 10 1111111111111111111111111111111111111111111111111111111111111111 2222222222222222222222222222222222222222222222222222222222222222 3333333333333333333333333333333333333333333333333333333333333333 ^
 -global-pin 01020304050f 03 || goto fail

echo.
echo [3/4] Driver PC/SC
powershell -NoProfile -Command "if (Get-PnpDevice -FriendlyName '*Oracle Java Card PCSC Reader*' -ErrorAction SilentlyContinue) { exit 0 } else { exit 1 }"
if errorlevel 1 (
    pushd "%JC_HOME_SIMULATOR%\drivers\PCSC"
    jcdkPCSCCtrl.exe install
    jcdkPCSCCtrl.exe add 0
    popd
) else (
    echo     Da co dau doc "Oracle Java Card PCSC Reader" - bo qua.
)
sc config SCardSvr start= auto >nul
net start SCardSvr >nul 2>&1

echo.
echo [4/4] Build CAP + client
call "%~dp02-build-cap.bat" nopause || goto fail

echo.
echo ===== HOAN TAT. Tu gio chi can chay 3-khoi-dong-the-ao.bat =====
pause
exit /b 0

:fail
echo.
echo ===== CO LOI - xem thong bao phia tren =====
pause
exit /b 1
