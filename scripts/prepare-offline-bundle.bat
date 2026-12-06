@echo off
setlocal
echo === Preparing Offline Antora Bundle for AutoSpec Generator ===
set BUNDLE_DIR=src\main\resources\antora-bundle
set TMP_DIR=target\antora-bundle-tmp

if exist "%TMP_DIR%" rmdir /s /q "%TMP_DIR%"
mkdir "%TMP_DIR%"
mkdir "%BUNDLE_DIR%" 2>nul

pushd "%TMP_DIR%"
call npm init -y
call npm install --no-audit --no-fund @antora/cli @antora/site-generator
if errorlevel 1 (
    echo [ERROR] npm install failed. Check internet/proxy settings.
    popd
    exit /b 1
)
popd

echo Zipping Antora runtime into %BUNDLE_DIR%\antora-runtime.zip ...
powershell -NoProfile -Command "Compress-Archive -Path '%TMP_DIR%\*' -DestinationPath '%BUNDLE_DIR%\antora-runtime.zip' -Force"

echo Downloading Antora UI bundle into %BUNDLE_DIR%\ui-bundle.zip ...
powershell -NoProfile -Command "Invoke-WebRequest -Uri 'https://gitlab.com/antora/antora-ui-default/-/jobs/artifacts/HEAD/raw/build/ui-bundle.zip?job=bundle-stable' -OutFile '%BUNDLE_DIR%\ui-bundle.zip'"

echo.
echo [DONE] Bundled Antora files are ready in %BUNDLE_DIR%.
echo Now run: mvn clean package -DskipTests
endlocal
