@echo off
if not exist "bin\penreturn\PatientServer.class" (
    echo [NOTICE] Binary class files not found. Compiling first...
    call build.bat
)
echo Starting the web server only: patient and staff pages (no staff window)...
java -Dfile.encoding=UTF-8 -cp bin penreturn.PatientServer
if errorlevel 1 pause
