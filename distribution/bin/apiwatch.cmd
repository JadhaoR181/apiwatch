@echo off
setlocal DisableDelayedExpansion
"%~dp0..\runtime\bin\java.exe" --enable-native-access=ALL-UNNAMED -jar "%~dp0..\lib\apiwatch.jar" %*
exit /b %errorlevel%
