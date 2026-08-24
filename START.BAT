@echo off
setlocal

REM Sealbox → GitHub uploader
REM Run this from inside the unzipped Sealbox folder.
REM Uploads every file and folder as-is, preserving the tree.

echo.
echo === Sealbox to GitHub ===
echo.

where git >nul 2>&1
if errorlevel 1 (
    echo Git is not installed.
    echo Install it from https://git-scm.com/download/win then run this again.
    pause
    exit /b 1
)

if not exist "app\build.gradle.kts" (
    echo This does not look like the Sealbox folder.
    echo Put this .bat next to build.gradle.kts and gradlew, then run it.
    pause
    exit /b 1
)

if not exist ".git" (
    echo Initialising the repo...
    git init
    if errorlevel 1 goto fail
)

echo Staging every file and folder...
git add -A
if errorlevel 1 goto fail

git diff --cached --quiet
if errorlevel 1 (
    echo Committing...
    git commit -m "Sealbox 1.1.1"
    if errorlevel 1 goto fail
) else (
    echo Nothing new to commit.
)

git branch -M main

git remote get-url origin >nul 2>&1
if errorlevel 1 (
    echo.
    echo Paste your GitHub repo URL, e.g. https://github.com/beworkall/sealbox.git
    set /p REPO_URL="Repo URL: "
    git remote add origin !REPO_URL!
    if errorlevel 1 goto fail
)

echo.
echo Pushing to GitHub...
echo When it asks for a password, paste a Personal Access Token, not your GitHub password.
echo Create one at: https://github.com/settings/tokens  (scopes: repo, workflow)
echo.

git push -u origin main
if errorlevel 1 goto fail

echo.
echo === Done. Open the Actions tab on GitHub to watch the build. ===
pause
exit /b 0

:fail
echo.
echo Something failed above. Read the last message and try again.
pause
exit /b 1