@echo off
rem =====================================================================
rem  KHOI DONG THE AO (thay cho JCIDE):
rem   1. Chay Oracle Java Card Simulator (cua so rieng, cong 9025)
rem   2. Nap applet MarketCard vao the ao (neu chua co)
rem  Sau do mo phan mem quay (NetBeans hoac host\run.bat) va chon dau doc
rem  "Oracle Java Card PCSC Reader 0".
rem  Them tham so -reinstall de go applet cu va nap ban moi (MAT DU LIEU THE).
rem =====================================================================
setlocal
call "%~dp0env.bat" || goto fail
cd /d "%~dp0"

if not exist "%MC_CAP%" call "%~dp02-build-cap.bat" nopause || goto fail
if not exist "client\bin\module-info.class" call "%~dp02-build-cap.bat" nopause || goto fail

netstat -an | find ":%MC_PORT% " | find "LISTENING" >nul
if errorlevel 1 (
    echo Khoi dong Oracle Java Card Simulator...
    start "Oracle Java Card Simulator - dung dong cua so nay khi dang demo" /D "%JC_HOME_SIMULATOR%\runtime\bin" "%JC_HOME_SIMULATOR%\runtime\bin\jcsw.exe" -p=%MC_PORT%
    for /l %%i in (1,1,30) do (
        timeout /t 1 >nul
        netstat -an | find ":%MC_PORT% " | find "LISTENING" >nul && goto sim_ready
    )
    echo [LOI] Simulator khong mo cong %MC_PORT% sau 30 giay.
    goto fail
) else (
    echo Simulator da chay san tren cong %MC_PORT%.
)
:sim_ready

echo Nap applet MarketCard...
"%JAVA_HOME%\bin\java" -p "%MC_MODPATH%" --add-modules ALL-MODULE-PATH -m marketcard.deploy/marketcard.deploy.DeployMarketCard ^
 "-cap=%MC_CAP%" "-props=%MC_KEYS%" "-host=socket:localhost:%MC_PORT%" %* || goto fail

echo.
echo ===== THE AO SAN SANG =====
echo  Mo phan mem quay (NetBeans: Run project "host", hoac host\run.bat),
echo  chon dau doc "%MC_READER%" roi bam Ket noi.
echo  Giu cua so "Oracle Java Card Simulator" mo trong luc demo.
if not "%~1"=="nopause" pause
exit /b 0

:fail
echo.
echo ===== CO LOI - xem thong bao phia tren =====
pause
exit /b 1
