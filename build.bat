@echo off
cd /d "%~dp0"
where mvn >nul 2>nul
if errorlevel 1 (
  echo Nie znaleziono Maven.
  echo Otworz folder ArcadiaHunters w IntelliJ IDEA jako projekt Maven
  echo albo zainstaluj Apache Maven i uruchom ponownie build.bat.
  pause
  exit /b 1
)
mvn -U clean package
if errorlevel 1 (
  echo Budowanie nie powiodlo sie. Sprawdz Java 21 i polaczenie z repozytorium PaperMC.
  pause
  exit /b 1
)
echo Gotowy plugin: target\ArcadiaHunters-1.0.0.jar
pause
