@echo off
if not exist "bin\penreturn\PatientServer.class" (
    echo [NOTICE] Binary class files not found. Compiling first...
    call build.bat
)
echo Starting the patient check-in app only (no staff window)...
java -Dfile.encoding=UTF-8 -cp bin penreturn.PatientServer
