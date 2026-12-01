@echo off
echo ===================================================
echo   Compiling PenReturn Pure Java Application...
echo ===================================================
if not exist "bin" mkdir bin
javac -encoding UTF-8 -d bin src\backend\penreturn\*.java
if %ERRORLEVEL% equ 0 (
    echo [SUCCESS] Compilation completed without errors.
) else (
    echo [ERROR] Compilation failed.
)
