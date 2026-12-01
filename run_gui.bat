@echo off
if not exist "bin\penreturn\GuiUI.class" (
    echo [NOTICE] Binary class files not found. Compiling first...
    call build.bat
)
echo Starting PenReturn staff window (patient check-in app starts with it)...
start "" javaw -Dfile.encoding=UTF-8 -cp bin penreturn.Main --gui
