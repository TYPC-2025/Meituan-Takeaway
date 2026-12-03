param([switch]$Deploy)
$ErrorActionPreference = 'Stop'
$tomcat = Join-Path $PSScriptRoot 'apache-tomcat-9.0.124'
$target = Join-Path $tomcat 'webapps/order'
if ($Deploy -or !(Test-Path $target)) {
    New-Item -ItemType Directory $target -Force | Out-Null
    Copy-Item -Path (Join-Path $PSScriptRoot 'site/order/*') -Destination $target -Recurse -Force
}
$listener = Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
if ($listener) {
    $owner = Get-CimInstance Win32_Process -Filter "ProcessId=$($listener.OwningProcess)"
    if ($owner.CommandLine -notlike "*$tomcat*") { throw 'Port 8080 is occupied by another service.' }
    Write-Host 'Project Tomcat already running.'
    exit 0
}
$env:JAVA_HOME = 'D:\Software\Java\temurin-11'
$env:CATALINA_HOME = $tomcat
$env:CATALINA_BASE = $tomcat
Start-Process -FilePath 'cmd.exe' -ArgumentList @('/c', ('"' + $tomcat + '\bin\catalina.bat" run')) -WindowStyle Hidden -RedirectStandardOutput (Join-Path $PSScriptRoot 'tomcat.out.log') -RedirectStandardError (Join-Path $PSScriptRoot 'tomcat.err.log')
$deadline = (Get-Date).AddSeconds(30)
do {
    try {
        $response = Invoke-WebRequest 'http://localhost:8080/order/shop_list_data.json' -TimeoutSec 2
        if ($response.StatusCode -eq 200) { Write-Host 'Tomcat ready'; exit 0 }
    } catch {}
    Start-Sleep -Milliseconds 500
} until ((Get-Date) -gt $deadline)
throw 'Tomcat startup timed out. Check server/tomcat.err.log.'
