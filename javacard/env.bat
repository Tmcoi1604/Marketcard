@echo off
rem ===== Duong dan dung chung cho cac script trong thu muc javacard =====
rem Sua o day neu ban cai JDK / Java Card Kit o noi khac.
if not exist "%JAVA_HOME%\bin\javac.exe" set "JAVA_HOME=C:\Program Files\Java\jdk-25.0.5.1"
if not exist "%JC_HOME_SIMULATOR%\runtime\bin\jcsw.exe" set "JC_HOME_SIMULATOR=C:\JavaCard\simulator"
if not exist "%JC_HOME_TOOLS%\lib\tools.jar" set "JC_HOME_TOOLS=C:\JavaCard\tools"
set "MC_JC=%~dp0"
set "MC_KEYS=%~dp0scp-keys.properties"
set "MC_CAP=%~dp0deliverables\marketcard\javacard\marketcard.cap"
set "MC_PORT=9025"
set "MC_READER=Oracle Java Card PCSC Reader 0"
set "MC_MODPATH=%~dp0client\bin;%JC_HOME_SIMULATOR%\client\AMService\amservice.jar;%JC_HOME_SIMULATOR%\client\COMService\socketprovider.jar"

if not exist "%JAVA_HOME%\bin\javac.exe" (
    echo [LOI] Khong tim thay JDK tai "%JAVA_HOME%". Sua JAVA_HOME trong env.bat.
    exit /b 1
)
if not exist "%JC_HOME_SIMULATOR%\runtime\bin\jcsw.exe" (
    echo [LOI] Khong tim thay Java Card Simulator tai "%JC_HOME_SIMULATOR%".
    exit /b 1
)
if not exist "%JC_HOME_TOOLS%\lib\tools.jar" (
    echo [LOI] Khong tim thay Java Card Tools tai "%JC_HOME_TOOLS%".
    exit /b 1
)
exit /b 0
