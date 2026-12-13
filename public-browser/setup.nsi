Unicode true
Name "Internet Explorer Community"
OutFile "InternetExplorer_Public_Setup.exe"
Icon "app/icon.ico"
RequestExecutionLevel user
ShowInstDetails show
Page instfiles
Section
 InitPluginsDir
 SetOutPath "$PLUGINSDIR"
 File "app.zip"
 File "setup.ps1"
 ExecWait '"$SYSDIR\WindowsPowerShell\v1.0\powershell.exe" -NoLogo -NoProfile -File "$PLUGINSDIR\setup.ps1"' $0
 IntCmp $0 0 ok
 MessageBox MB_OK|MB_ICONEXCLAMATION "Installation failed / Instalacja nieudana."
 SetErrorLevel 1
 Abort
 ok:
SectionEnd
