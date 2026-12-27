!macro customInstall
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\ForgeBrowser" "" "Forge Browser"
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\ForgeBrowser\shell\open\command" "" '"$INSTDIR\Forge Browser.exe"'
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\ForgeBrowser\Capabilities" "ApplicationName" "Forge Browser"
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\ForgeBrowser\Capabilities" "ApplicationDescription" "Forge Browser"
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\ForgeBrowser\Capabilities\URLAssociations" "http" "ForgeBrowserURL"
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\ForgeBrowser\Capabilities\URLAssociations" "https" "ForgeBrowserURL"
  WriteRegStr HKCU "Software\Classes\ForgeBrowserURL" "" "Forge Browser URL"
  WriteRegStr HKCU "Software\Classes\ForgeBrowserURL\shell\open\command" "" '"$INSTDIR\Forge Browser.exe" "%1"'
  WriteRegStr HKCU "Software\RegisteredApplications" "ForgeBrowser" "Software\Clients\StartMenuInternet\ForgeBrowser\Capabilities"
!macroend
!macro customUnInstall
  DeleteRegKey HKCU "Software\Clients\StartMenuInternet\ForgeBrowser"
  DeleteRegKey HKCU "Software\Classes\ForgeBrowserURL"
  DeleteRegValue HKCU "Software\RegisteredApplications" "ForgeBrowser"
!macroend
