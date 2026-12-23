<#
.SYNOPSIS
Creates one fresh unconfirmed RainReady report in Firestore under a separate dummy student UID
so the signed-in tester on the emulator can test "Confirm a report" (Task 4).

Uses ID prefix `DEMO_STORM_` so the leave-now GitHub robot ignores it.

.EXAMPLE
.\tools\seed-usability-report.ps1
.\tools\seed-usability-report.ps1 -Zone Z5 -Lat 3.1246 -Lng 101.6525 -Note "Water pooling near Science walkway"
#>
param(
    [string]$Zone = "Z6",
    [double]$Lat = 3.1208,
    [double]$Lng = 101.6537,
    [ValidateSet("flood", "fallen tree", "blocked drain")]
    [string]$Category = "flood",
    [string]$Note = "Water pooling near Main Library steps (usability test)"
)

$ErrorActionPreference = "Stop"

$token = (gcloud auth print-access-token 2>$null).Trim()
if (-not $token) {
    Write-Error "Could not get gcloud access token. Run 'gcloud auth login' first."
    exit 1
}

$projectId = "rainready-app"
$baseUrl = "https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents"
$headers = @{
    "Authorization" = "Bearer $token"
    "Content-Type"  = "application/json"
}

$nowIso = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ss.fffZ")
$stamp = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$reportId = "DEMO_STORM_USABILITY_$stamp"
$otherUid = "usability_seed_other_student"

# 1. Public report doc: reports/{reportId}
$reportBody = @{
    fields = @{
        reportId     = @{ stringValue = $reportId }
        zoneId       = @{ stringValue = $Zone }
        category     = @{ stringValue = $Category }
        note         = @{ stringValue = $Note }
        lat          = @{ doubleValue = $Lat }
        lng          = @{ doubleValue = $Lng }
        createdAt    = @{ timestampValue = $nowIso }
        status       = @{ stringValue = "unconfirmed" }
        confirmCount = @{ integerValue = "1" }
        photoCount   = @{ integerValue = "0" }
        flagCount    = @{ integerValue = "0" }
        fixedAt      = @{ nullValue = $null }
    }
} | ConvertTo-Json -Depth 5

# 2. Private ownership doc: reports_private/{reportId}
$privateBody = @{
    fields = @{
        reportId      = @{ stringValue = $reportId }
        createdBy     = @{ stringValue = $otherUid }
        reporterEmail = @{ stringValue = "demo-student2@siswa.um.edu.my" }
        createdAt     = @{ timestampValue = $nowIso }
    }
} | ConvertTo-Json -Depth 5

# 3. Initial confirmation doc: reports/{reportId}/confirmations/{otherUid}
$confirmBody = @{
    fields = @{
        userId    = @{ stringValue = $otherUid }
        createdAt = @{ timestampValue = $nowIso }
    }
} | ConvertTo-Json -Depth 5

Invoke-RestMethod -Method Patch -Uri "$baseUrl/reports/$reportId" -Headers $headers -Body $reportBody | Out-Null
Invoke-RestMethod -Method Patch -Uri "$baseUrl/reports_private/$reportId" -Headers $headers -Body $privateBody | Out-Null
Invoke-RestMethod -Method Patch -Uri "$baseUrl/reports/$reportId/confirmations/$otherUid" -Headers $headers -Body $confirmBody | Out-Null

Write-Host "Created unconfirmed test report: $reportId" -ForegroundColor Green
Write-Host "  Zone: $Zone | Category: $Category | Location: $Lat, $Lng"
Write-Host "  Reporter: demo-student2@siswa.um.edu.my (different from your emulator account)"
Write-Host "  Your tester can now tap this grey pin on the Map and confirm 'Still flooded'!"
