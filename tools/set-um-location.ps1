<#
.SYNOPSIS
Sets the running Android Emulator's GPS location to a Universiti Malaya (UM) campus spot
for RainReady usability testing.

.EXAMPLE
.\tools\set-um-location.ps1
.\tools\set-um-location.ps1 -Spot KK8
.\tools\set-um-location.ps1 -Spot FSKTM
#>
param(
    [ValidateSet("KK3", "KK8", "FSKTM", "Central")]
    [string]$Spot = "KK3"
)

$adb = Get-Command adb -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Source
if (-not $adb) {
    $adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
}

if (-not (Test-Path $adb)) {
    Write-Error "adb.exe not found. Open Android Studio or add platform-tools to PATH."
    exit 1
}

# Note: `adb emu geo fix` expects <longitude> <latitude> (lon FIRST, lat SECOND).
$coords = @{
    "KK3"     = @{ Lon = 101.65010; Lat = 3.12382; Label = "KK3 (Zone 2 - has usual + alternate path to FASS)" }
    "KK8"     = @{ Lon = 101.64935; Lat = 3.12992; Label = "KK8 (Zone 1 - usual path to FSKTM)" }
    "FSKTM"   = @{ Lon = 101.65069; Lat = 3.12821; Label = "FSKTM (Zone 1)" }
    "Central" = @{ Lon = 101.65290; Lat = 3.12310; Label = "Central UM" }
}

$target = $coords[$Spot]
Write-Host "Setting emulator GPS to $($target.Label): lat=$($target.Lat), lon=$($target.Lon) ..."
& $adb emu geo fix $target.Lon $target.Lat

if ($LASTEXITCODE -eq 0) {
    Write-Host "Done! Emulator GPS is now inside UM ($Spot)." -ForegroundColor Green
} else {
    Write-Error "Failed to set GPS. Make sure your Android emulator is running."
}
