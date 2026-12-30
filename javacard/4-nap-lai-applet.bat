@echo off
rem Sau khi SUA CODE APPLET: build lai CAP, go applet cu va nap ban moi.
rem Luu y: the ao se tro ve "the trang" (mat du lieu da phat hanh tren the).
setlocal
call "%~dp02-build-cap.bat" nopause || (pause & exit /b 1)
call "%~dp03-khoi-dong-the-ao.bat" -reinstall
