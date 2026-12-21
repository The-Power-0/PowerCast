param([string]$Task = ":app:assembleDebug")
$ErrorActionPreference = "Stop"
Push-Location $PSScriptRoot
try {
    & gradle $Task --no-daemon
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
} finally {
    Pop-Location
}
