$env:JAVA_HOME = 'D:\Software\Java\temurin-11'
$env:CATALINA_HOME = Join-Path $PSScriptRoot 'apache-tomcat-9.0.124'
$env:CATALINA_BASE = $env:CATALINA_HOME
$listener = Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
if (!$listener) { Write-Host 'Project Tomcat already stopped.'; exit 0 }
$owner = Get-CimInstance Win32_Process -Filter "ProcessId=$($listener.OwningProcess)"
if ($owner.CommandLine -notlike "*$env:CATALINA_HOME*") { throw 'Port 8080 belongs to another service.' }
& (Join-Path $env:CATALINA_HOME 'bin/shutdown.bat')
