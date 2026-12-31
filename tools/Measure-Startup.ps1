<#
Measure cold process starts on an unlocked test device. Force-stops only the chosen
test variant between trials. Does not clear app data or read notification contents.
#>
param(
    [Parameter(Mandatory)][string]$Serial,
    [ValidateSet("benchmark", "debug")][string]$Variant = "benchmark",
    [ValidateRange(1, 20)][int]$Trials = 3,
    [ValidateRange(1, 120)][int]$ObserveSeconds = 10
)

$ErrorActionPreference = "Stop"
$base = "io.github.ramenagii.notiglance"
$package = "$base.$Variant"
$component = "$package/$base.ui.MainActivity"

function Invoke-DeviceShell {
    $result = & adb -s $Serial shell @args
    if ($LASTEXITCODE -ne 0) { throw "Device command failed: $($args[0])" }
    $result
}

if ((Invoke-DeviceShell getprop sys.boot_completed) -ne "1") { throw "Wait for boot to complete." }
if (!(Invoke-DeviceShell pm path $package)) { throw "Install $package before testing." }

$failed = 0
for ($trial = 1; $trial -le $Trials; $trial++) {
    $launch = (Invoke-DeviceShell am start -S -W -n $component) -join "`n"
    $time = if ($launch -match '(?m)^TotalTime:\s*(\d+)') { [int]$Matches[1] }
    $cold = $launch -match '(?m)^LaunchState:\s*COLD\b'
    $ok = $launch -match '(?m)^Status:\s*ok\b'
    $before = & adb -s $Serial shell pidof $package
    Start-Sleep -Seconds $ObserveSeconds
    $after = & adb -s $Serial shell pidof $package
    $resumed = Invoke-DeviceShell dumpsys activity activities |
        Where-Object { $_ -match '(topResumedActivity|mResumedActivity)' -and $_.Contains($component) }
    $focused = Invoke-DeviceShell dumpsys window |
        Where-Object { $_ -match 'mCurrentFocus=' -and $_.Contains($component) }
    $sameProcess = $before -and $before -eq $after
    $alive = $sameProcess -and [bool]$resumed
    $exitReason = if ($before -and !$sameProcess) {
        # Android 11+ records process exits. Only report the reason for this trial's PID.
        $history = (Invoke-DeviceShell dumpsys activity exit-info $package) -join "`n"
        foreach ($entry in ($history -split 'ApplicationExitInfo #')) {
            if ($entry -match "\bpid=$before\b" -and $entry -match '\breason=\d+\s+\(([A-Z_ ]+)\)') {
                $Matches[1]
                break
            }
        }
    }
    $pss = if ($alive) {
        $memory = (Invoke-DeviceShell dumpsys meminfo $package) -join "`n"
        if ($memory -match 'TOTAL PSS:\s*(\d+)') { [int]$Matches[1] }
    }
    $passed = $ok -and $cold -and $alive -and [bool]$focused -and ($time -gt 0)
    if (!$passed) { $failed++ }
    [pscustomobject]@{
        Trial = $trial
        Cold = $cold
        TotalMs = $time
        SameProcess = $sameProcess
        ExitReason = $exitReason
        Foreground = $alive
        Focused = [bool]$focused
        PssKiB = $pss
        Passed = $passed
    }
}
if ($failed) { throw "$failed of $Trials launches failed or lacked a valid cold-start measurement." }
