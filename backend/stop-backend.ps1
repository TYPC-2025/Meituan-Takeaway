$ErrorActionPreference = 'Stop'
$listener = Get-NetTCPConnection -LocalPort 8081 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
if (!$listener) { Write-Host 'Backend already stopped.'; return }
$owner = Get-CimInstance Win32_Process -Filter "ProcessId=$($listener.OwningProcess)"
if ($owner.CommandLine -notlike '*takeaway-backend-1.0.0.jar*') { throw 'Refusing to stop another service.' }
Stop-Process -Id $listener.OwningProcess
Write-Host 'Project backend stopped. MySQL data is retained.'
