param([switch]$Build)
$ErrorActionPreference = 'Stop'
$project = Split-Path $PSScriptRoot -Parent
Push-Location $project
try {
    & 'D:\Program Files\python\python.exe' (Join-Path $project 'scripts/init-project-mysql.py')
    if ($LASTEXITCODE -ne 0) { throw 'Project MySQL startup failed.' }
    $jar = Join-Path $PSScriptRoot 'target/takeaway-backend-1.0.0.jar'
    if ($Build -and (Get-NetTCPConnection -LocalPort 8081 -State Listen -ErrorAction SilentlyContinue)) {
        throw 'Stop the running backend with backend/stop-backend.ps1 before rebuilding its JAR.'
    }
    if ($Build -or !(Test-Path $jar)) {
        Push-Location (Join-Path $project 'merchant')
        try {
            if (!(Test-Path 'node_modules/vue')) {
                & npm.cmd ci --no-fund --no-audit
                if ($LASTEXITCODE -ne 0) { throw 'Merchant dependency installation failed.' }
            }
            & npm.cmd run build
            if ($LASTEXITCODE -ne 0) { throw 'Merchant frontend build failed.' }
        } finally { Pop-Location }
        $env:JAVA_HOME = 'C:\Users\30665\.jdks\temurin-17'
        & 'D:\Program Files\apache-maven-3.9.14\bin\mvn.cmd' -B -f (Join-Path $PSScriptRoot 'pom.xml') package -DskipTests
        if ($LASTEXITCODE -ne 0) { throw 'Backend build failed.' }
    }
    $listener = Get-NetTCPConnection -LocalPort 8081 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($listener) {
        $owner = Get-CimInstance Win32_Process -Filter "ProcessId=$($listener.OwningProcess)"
        if ($owner.CommandLine -notlike '*takeaway-backend-1.0.0.jar*') { throw 'Port 8081 belongs to another service.' }
        Write-Host 'Business backend already running.'
        return
    }
    $config = Get-Content (Join-Path $PSScriptRoot '.local/database.json') -Raw | ConvertFrom-Json
    $env:TAKEAWAY_DB_PASSWORD = $config.password
    $process = Start-Process -FilePath 'C:\Users\30665\.jdks\temurin-17\bin\java.exe' -ArgumentList @('-jar', ('"' + $jar + '"'), '--spring.profiles.active=local-demo') -WorkingDirectory $PSScriptRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $PSScriptRoot '.local/backend.out.log') -RedirectStandardError (Join-Path $PSScriptRoot '.local/backend.err.log')
    Set-Content (Join-Path $PSScriptRoot '.local/backend.pid') $process.Id
    $deadline = (Get-Date).AddSeconds(60)
    do {
        try {
            $response = Invoke-RestMethod 'http://localhost:8081/api/v1/health' -TimeoutSec 2
            if ($response.status -eq 'UP') { Write-Host 'Business API ready on http://localhost:8081/api/v1/'; return }
        } catch {}
        if ($process.HasExited) { throw 'Backend exited. Check backend/.local/backend.out.log.' }
        Start-Sleep -Milliseconds 500
    } until ((Get-Date) -gt $deadline)
    throw 'Backend startup timed out.'
} finally {
    Remove-Item Env:TAKEAWAY_DB_PASSWORD -ErrorAction SilentlyContinue
    Pop-Location
}
