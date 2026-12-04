@echo off
if not exist "bin\penreturn\Main.class" (
    echo [NOTICE] Binary class files not found. Compiling first...
    call build.bat
)
echo Starting PenReturn (FRONTEND in config.txt: WEB or CONSOLE)...
chcp 65001 >nul
java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -cp bin penreturn.Main %*
if errorlevel 1 pause
