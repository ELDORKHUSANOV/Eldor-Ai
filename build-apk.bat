@echo off
REM ELDOR AI — Windows'da APK yig'ish (Android Studio o'rnatilgan bo'lishi kerak)
setlocal
if not defined JAVA_HOME (
  if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\java.exe" set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
)
if not exist local.properties (
  echo sdk.dir=%LOCALAPPDATA:\=\\%\\Android\\Sdk> local.properties
)
call gradlew.bat testDebugUnitTest assembleDebug copyApks
if errorlevel 1 (
  echo.
  echo [XATO] Yig'ish muvaffaqiyatsiz. Yuqoridagi xabarlarni o'qing.
  exit /b 1
)
echo.
echo [OK] APK tayyor: %CD%\release\ELDOR-AI-debug.apk
endlocal
