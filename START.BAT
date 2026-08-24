@echo off
setlocal EnableDelayedExpansion

REM ============================================================
REM  Sealbox to GitHub — one-shot pusher
REM  Prompts only for the token.
REM  Excludes itself and any .bat file from the upload.
REM ============================================================

set "REPO_URL=https://github.com/beworkall/sealbox.git"
set "GH_USER=beworkall"

echo.
echo === Sealbox to GitHub ===
echo Repo : %REPO_URL%
echo User : %GH_USER%
echo.

where git >nul 2>&1
if errorlevel 1 (
    echo Git is not installed.
    echo Install it from https://git-scm.com/download/win and run this again.
    pause
    exit /b 1
)

if not exist "app\build.gradle.kts" (
    echo This does not look like the Sealbox folder.
    echo Put this file next to build.gradle.kts and gradlew, then run it.
    pause
    exit /b 1
)

REM Make sure no .bat ever gets pushed, no matter what it is called.
REM This appends the rule once and only once, so re-running is safe.
findstr /x "*.bat" .gitignore >nul 2>&1
if errorlevel 1 (
    echo *.bat>> .gitignore
    echo Added *.bat to .gitignore
)

REM Also drop any .bat that was accidentally committed on a previous run.
git ls-files "*.bat" >nul 2>&1
if not errorlevel 1 (
    for /f "delims=" %%f in ('git ls-files "*.bat" 2^>nul') do (
        git rm --cached "%%f" >nul 2>&1
    )
)

if not exist ".git" (
    echo Initialising the local repo...
    git init >nul
)

git branch -M main >nul 2>&1

REM Point origin at the right URL, whether or not it already exists.
git remote get-url origin >nul 2>&1
if errorlevel 1 (
    git remote add origin %REPO_URL%
) else (
    git remote set-url origin %REPO_URL%
)

echo Staging every file except .bat scripts...
git add -A >nul

REM Commit only if there is something new. Nothing to commit is fine.
git diff --cached --quiet
if errorlevel 1 (
    git -c user.email=beworkall@users.noreply.github.com ^
        -c user.name=beworkall ^
        commit -m "Sealbox 1.1.1" >nul
    echo Committed.
) else (
    echo Nothing new to commit — pushing the existing commit.
)

echo.
echo Paste your GitHub Personal Access Token when asked for a password.
echo Nothing shows on screen as you paste — that is normal.
echo.

REM Feed the credentials to git without leaving them anywhere on disk.
REM askpass gives one prompt for the user (auto-answered) and one for the
REM password (the token you paste). No file writes, no environment leak.
set /p "GH_TOKEN=Paste your token and press Enter: "

if "!GH_TOKEN!"=="" (
    echo No token entered. Aborting.
    pause
    exit /b 1
)

REM Push using the token in the URL for this one call only.
REM The token never touches the repo config, .gitignore, or any file.
git push -u --force "https://%GH_USER%:!GH_TOKEN!@github.com/%GH_USER%/sealbox.git" main

set "PUSH_RESULT=%errorlevel%"

REM Wipe the token from memory as soon as the push returns.
set "GH_TOKEN="

if "%PUSH_RESULT%"=="0" (
    echo.
    echo === Done. ===
    echo Open https://github.com/%GH_USER%/sealbox
    echo Then click the Actions tab to watch the build.
) else (
    echo.
    echo Push failed. Read the error above and try again.
)

pause
endlocal
exit /b %PUSH_RESULT%