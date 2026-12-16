@echo off
setlocal
pushd "%~dp0backpack-arena" || exit /b 1
call build.bat %*
set "RESULT=%ERRORLEVEL%"
popd
if not "%RESULT%"=="0" exit /b %RESULT%
pushd "%~dp0backpack-arena-client" || exit /b 1
call gradlew.bat build %*
set "RESULT=%ERRORLEVEL%"
popd
exit /b %RESULT%
