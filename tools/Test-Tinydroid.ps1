<#
.SYNOPSIS
  Smoke-tests any Android app in Tinydroid: opens it, takes a screenshot and reports crashes.
  If it fails, tries again with Tinydroid's compatibility modes and says which one worked.
.EXAMPLE
  .\tools\Test-Tinydroid.ps1 app\build\outputs\apk\debug\app-debug.apk
  .\tools\Test-Tinydroid.ps1 C:\Downloads\apks -Net
  .\tools\Test-Tinydroid.ps1 app.apk -Steps "tap 360 1215; wait 1000; shot {out}\inbox.png"
  Steps (tap, swipe, key, text) only work for debuggable apps. {out} is the output folder.
#>
param(
    [Parameter(Mandatory)][string[]]$Path,
    [string]$Steps = "",
    [int]$WaitMs = 6000,
    [string]$Out = "promo\out\tinydroid",
    [switch]$Net
)
$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.IO.Compression.FileSystem
$Out = (New-Item -ItemType Directory -Force $Out).FullName
$modes = @("", "--no-jit", "--gl cpu", "--no-pack")

$apps = foreach ($p in $Path) { Get-ChildItem $p -File | Where-Object Extension -In ".apk", ".xapk", ".apks", ".apkm" }
if (-not $apps) { throw "No Android apps found in $Path" }

$results = foreach ($app in $apps) {
    $zip = [IO.Compression.ZipFile]::OpenRead($app.FullName)
    try { $abis = @($zip.Entries.FullName | Where-Object { $_ -match "^lib/([^/]+)/" } | ForEach-Object { $_.Split("/")[1] } | Sort-Object -Unique) }
    finally { $zip.Dispose() }
    if ($abis.Count -and $abis -notcontains "arm64-v8a") {
        [pscustomobject]@{ App = $app.Name; Result = "UNSUPPORTED"; Mode = ""; Detail = "Only has $($abis -join ', ') code; Tinydroid needs arm64-v8a" }
        continue
    }
    $name = $app.BaseName -replace "[^\w.-]", "_"
    $found = $null
    foreach ($mode in $modes) {
        $shot = "$Out\$name.png"; $log = "$Out\$name.log"
        Remove-Item $shot -ErrorAction SilentlyContinue
        $script = "wait $WaitMs; $($Steps.Replace('{out}', $Out).TrimEnd('; ')); shot $shot".Replace("; ;", ";")
        $flags = "--no-stats $mode $(if ($Net) { '--net' })"
        # cmd keeps stderr as plain text; Windows PowerShell would turn each line into an error.
        cmd /c "tinydroid $flags `"$($app.FullName)`" --script `"$script`" > `"$log`" 2>&1"
        $crash = Select-String $log -Pattern 'Crash\("(.{0,160})' | Select-Object -First 1
        $drawn = Select-String $log -Pattern 'Drawn\("(?!id\.tinydroid)' -Quiet
        $detail = if ($crash) { $crash.Matches[0].Groups[1].Value } elseif (-not $drawn) { "Never drew a screen; see $log" } else { $shot }
        if (-not $crash -and $drawn -and (Test-Path $shot)) { $found = $mode; break }
        if (-not $firstDetail) { $firstDetail = $detail }
    }
    if ($null -ne $found) {
        [pscustomobject]@{ App = $app.Name; Result = "OK"; Mode = $(if ($found) { $found } else { "normal" }); Detail = $shot }
    } else {
        [pscustomobject]@{ App = $app.Name; Result = "FAILED"; Mode = "all"; Detail = $firstDetail }
    }
    $firstDetail = $null
}
$results | Format-Table -AutoSize -Wrap
if ($results.Result -contains "FAILED") { exit 1 }
