@echo off
setlocal

echo.
echo === Sealbox to GitHub ===
echo Working folder: %cd%
echo.

if not exist "app\build.gradle.kts" (
    echo.
    echo This .bat is in the wrong folder.
    echo It needs to be in the folder that has build.gradle.kts and the app folder.
    echo You are probably one level too high — move it into the inner Sealbox folder.
    pause & exit /b 1
)

REM Keep .bat files out of the upload no matter what they are called.
findstr /x "*.bat" .gitignore >nul 2>&1 || echo *.bat>> .gitignore

if not exist ".git" git init >nul
git branch -M main >nul 2>&1

git remote get-url origin >nul 2>&1
if errorlevel 1 (
    git remote add origin https://github.com/beworkall/sealbox.git
) else (
    git remote set-url origin https://github.com/beworkall/sealbox.git
)

git add -A >nul
git diff --cached --quiet
if errorlevel 1 (
    git -c user.email=beworkall@users.noreply.github.com -c user.name=beworkall commit -m "Sealbox 1.1.1" >nul
    echo Committed.
) else (
    echo Nothing new to commit.
)

echo Pushing...
git push -u --force origin main

if %errorlevel%==0 (
    echo.
    echo === Done. Refresh https://github.com/beworkall/sealbox ===
) else (
    echo.
    echo Push failed. Paste the last few lines and I will fix it.
)

pause