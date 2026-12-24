@echo off
setlocal
cd /d "%~dp0" || exit /b 1
set "jar=.mvn\wrapper\maven-wrapper.jar"
set "java=java.exe"
if defined JAVA_HOME set "java=%JAVA_HOME%\bin\java.exe"
if exist "%jar%" goto launch
set "tempJar=%jar%.%RANDOM%.tmp"
curl.exe --fail --silent --show-error --proto "=https" --connect-timeout 15 --max-time 120 -o "%tempJar%" "https://repo.maven.apache.org/maven2/org/apache/maven/wrapper/maven-wrapper/3.3.4/maven-wrapper-3.3.4.jar" || exit /b 1
move /y "%tempJar%" "%jar%" >nul || exit /b 1
:launch
"%java%" "-Dmaven.multiModuleProjectDirectory=%CD%" -classpath "%jar%" org.apache.maven.wrapper.MavenWrapperMain %*
exit /b %ERRORLEVEL%
