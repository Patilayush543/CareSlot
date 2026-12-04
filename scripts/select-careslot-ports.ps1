$listeners = @(Get-NetTCPConnection -State Listen -ErrorAction SilentlyContinue | ForEach-Object { $_.LocalPort })

$apiPort = if ($env:CARESLOT_PORT) {
    [int]$env:CARESLOT_PORT
} elseif ($env:PORT) {
    [int]$env:PORT
} else {
    8080
}
while ($apiPort -lt 8100 -and $listeners -contains $apiPort) { $apiPort++ }
if ($apiPort -lt 8080 -or $apiPort -ge 8100) {
    throw 'No free CareSlot API port between 8080 and 8099.'
}

$frontendPort = if ($env:CARESLOT_FRONTEND_PORT) {
    [int]$env:CARESLOT_FRONTEND_PORT
} else {
    5173
}
while ($frontendPort -lt 5200 -and $listeners -contains $frontendPort) { $frontendPort++ }
if ($frontendPort -lt 5173 -or $frontendPort -ge 5200) {
    throw 'No free CareSlot frontend port between 5173 and 5199.'
}

Write-Output "$apiPort,$frontendPort"
