@echo off
rem Bien dich applet\src\marketcard\MarketCardApplet.java -> deliverables\...\marketcard.cap
rem va bien dich client nap applet (client\bin).
setlocal
call "%~dp0env.bat" || goto fail
cd /d "%~dp0"

echo == Bien dich applet ==
if exist build\applet rmdir /s /q build\applet
if exist deliverables rmdir /s /q deliverables
mkdir build\applet
"%JAVA_HOME%\bin\javac" -g --release 8 -nowarn -Xlint:-options -encoding UTF-8 ^
 -cp "%JC_HOME_TOOLS%\lib\api_classic-3.2.0.jar;%JC_HOME_TOOLS%\lib\api_classic_annotations-3.2.0.jar" ^
 -d build\applet ..\applet\src\marketcard\MarketCardApplet.java || goto fail

echo == Chuyen doi sang CAP (converter) ==
call "%JC_HOME_TOOLS%\bin\converter.bat" -config marketcard.conf
if not exist "%MC_CAP%" goto fail
echo     -^> %MC_CAP%

echo == Bien dich client nap applet ==
if exist client\bin rmdir /s /q client\bin
"%JAVA_HOME%\bin\javac" -g -encoding UTF-8 -d client\bin ^
 -p "%JC_HOME_SIMULATOR%\client\AMService\amservice.jar;%JC_HOME_SIMULATOR%\client\COMService\socketprovider.jar" ^
 client\src\module-info.java client\src\marketcard\deploy\DeployMarketCard.java || goto fail

echo == Build xong ==
if not "%~1"=="nopause" pause
exit /b 0

:fail
echo [LOI] Build that bai.
if not "%~1"=="nopause" pause
exit /b 1
