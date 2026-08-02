param(
    [int[]]$Ports = @(8760, 8091, 8280, 8094, 8087, 8483, 7086, 8088, 8062, 8985)
)

$killed = @()

foreach ($port in $Ports) {
    $listeners = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
    foreach ($listener in $listeners) {
        $processId = $listener.OwningProcess
        if ($killed -contains $processId) {
            continue
        }

        $proc = Get-Process -Id $processId -ErrorAction SilentlyContinue
        if ($null -eq $proc) {
            continue
        }

        if ($proc.ProcessName -ieq "java") {
            Write-Host "Stopping java PID $processId on port $port"
            Stop-Process -Id $processId -Force
            $killed += $processId
        } else {
            Write-Host "Port $port is used by non-java process '$($proc.ProcessName)' (PID $processId). Not stopping automatically."
        }
    }
}

Write-Host "Done."
