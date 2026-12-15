param(
    [Parameter(Mandatory = $true)][string]$Log
)

$ErrorActionPreference = 'Stop'
if (-not (Test-Path -LiteralPath $Log)) { throw "log not found: $Log" }

$lines = Get-Content -LiteralPath $Log -Encoding UTF8
$switch = @()
$ticks = @{}
$sources = @{}

foreach ($line in $lines) {
    if ($line -match '\[SwitchCorr\] epoch=(\d+) before=(\d+) after=(\d+) added=(-?\d+) kept=(\d+) dropped=(\d+)') {
        $switch += [pscustomobject]@{
            Epoch   = [int]$Matches[1]
            Before  = [int]$Matches[2]
            After   = [int]$Matches[3]
            Added   = [int]$Matches[4]
            Kept    = [int]$Matches[5]
            Dropped = [int]$Matches[6]
        }
    }
    elseif ($line -match '\[SwitchCorr\] tick epoch=(\d+) pending=(\d+) enqueued=(\d+) sent=(\d+)') {
        $epoch = [int]$Matches[1]
        $enq = [int]$Matches[3]
        if (-not $ticks.ContainsKey($epoch)) { $ticks[$epoch] = [pscustomobject]@{ Epoch = $epoch; Samples = 0; Enqueued = 0; MaxEnqueued = 0; Sent = 0 } }
        $entry = $ticks[$epoch]
        $entry.Samples++
        $entry.Enqueued += $enq
        $entry.Sent += [int]$Matches[4]
        if ($enq -gt $entry.MaxEnqueued) { $entry.MaxEnqueued = $enq }
    }
    elseif ($line -match '\[SwitchCorr\] source epoch=(\d+) .*caller=(\S+)') {
        $key = $Matches[2].Trim()
        if (-not $sources.ContainsKey($key)) { $sources[$key] = 0 }
        $sources[$key]++
    }
}

Write-Output '== switch backlog =='
if ($switch.Count -eq 0) {
    Write-Output '(no [SwitchCorr] epoch=... lines)'
} else {
    $switch | Sort-Object Epoch | Format-Table -AutoSize | Out-String | Write-Output
    $ratio = $switch | ForEach-Object { if ($_.Kept -gt 0) { [math]::Round($_.After / $_.Kept, 2) } else { 0 } }
    Write-Output ("after/kept ratio: " + ($ratio -join ', '))
}

Write-Output ''
Write-Output '== per-tick enqueue by epoch =='
if ($ticks.Count -eq 0) {
    Write-Output '(no [SwitchCorr] tick lines)'
} else {
    $ticks.Values | Sort-Object Epoch | Format-Table -AutoSize | Out-String | Write-Output
}

Write-Output ''
Write-Output '== enqueue source top 20 =='
if ($sources.Count -eq 0) {
    Write-Output '(no [SwitchCorr] source lines)'
} else {
    $sources.GetEnumerator() | Sort-Object Value -Descending | Select-Object -First 20 |
        ForEach-Object { "{0,6}  {1}" -f $_.Value, $_.Key } | Write-Output
}

Write-Output ''
Write-Output '== verdict hint =='
if ($switch.Count -gt 0) {
    $last = $switch | Sort-Object Epoch | Select-Object -Last 1
    if ($last.Kept -gt 0 -and $last.After -gt 2 * $last.Kept) {
        Write-Output ("after >> kept ({0} vs {1}): many columns re-enqueued after the switch." -f $last.After, $last.Kept)
    } else {
        Write-Output ("after ~ kept ({0} vs {1}): looks like old backlog being sent, not a full re-enqueue." -f $last.After, $last.Kept)
    }
}
