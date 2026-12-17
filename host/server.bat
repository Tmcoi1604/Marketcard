@echo off
REM Chay backend dang ky the (REST API + trang web) - mac dinh cong 8080
REM Tham so tuy chon: --port 8080 --host 0.0.0.0 --db data/marketcard.db
cd /d %~dp0
if not exist out\marketcard\app\ServerMain.class call build.bat
java -Dfile.encoding=UTF-8 -Djava.awt.headless=true -cp "out;lib/*" marketcard.app.ServerMain %*
