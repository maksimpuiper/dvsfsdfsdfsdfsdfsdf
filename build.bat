@echo off
setlocal
where java >nul 2>nul || (echo Java 21 is required. & pause & exit /b 1)
where gradle >nul 2>nul || (echo Gradle 8.10.2 or newer is required. Install Gradle, then run this file again. & pause & exit /b 1)
gradle build
if errorlevel 1 (echo Build failed. See the errors above.) else (echo Finished. The mod JAR is in build\libs\)
pause
