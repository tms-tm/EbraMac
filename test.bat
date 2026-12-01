@echo off
if not exist "bin\penreturn\SystemVerificationTest.class" (
    echo [NOTICE] Binary class files not found. Compiling first...
    call build.bat
)
echo Running PenReturn System Verification Test Suite...
java -ea -cp bin penreturn.SystemVerificationTest
