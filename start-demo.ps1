param([switch]$Build)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
& (Join-Path $PSScriptRoot 'server/start-server.ps1')
if ($LASTEXITCODE -ne 0) { throw 'Tomcat startup failed.' }
if ($Build) { & (Join-Path $PSScriptRoot 'backend/stop-backend.ps1') }
& (Join-Path $PSScriptRoot 'backend/start-backend.ps1') -Build:$Build
$env:JAVA_HOME = 'D:\Software\Java\temurin-11'
$adb = 'D:\SDK\platform-tools\adb.exe'
$emulator = 'D:\SDK\emulator\emulator.exe'
if ($Build -or !(Test-Path 'app\build\outputs\apk\debug\app-debug.apk')) {
    & .\gradlew.bat assembleDebug --console=plain
    if ($LASTEXITCODE -ne 0) { throw 'APK build failed.' }
}
$devices = & $adb devices
$serial = ($devices | Select-String '^(emulator-\d+)\s+device$' | Select-Object -First 1 | ForEach-Object { $_.Matches.Groups[1].Value })
if (!$serial) {
    Start-Process -FilePath $emulator -ArgumentList '-avd Meituan_API_32 -no-snapshot-load -gpu swiftshader -no-boot-anim' -WindowStyle Hidden -RedirectStandardOutput "$PSScriptRoot\emulator.out.log" -RedirectStandardError "$PSScriptRoot\emulator.err.log"
    $deadline = (Get-Date).AddMinutes(4)
    do {
        Start-Sleep -Seconds 2
        $serial = ((& $adb devices) | Select-String '^(emulator-\d+)\s+device$' | Select-Object -First 1 | ForEach-Object { $_.Matches.Groups[1].Value })
    } until ($serial -or (Get-Date) -gt $deadline)
    if (!$serial) { throw 'Emulator did not become available. Check emulator.err.log.' }
}
$deadline = (Get-Date).AddMinutes(4)
do {
    $boot = & $adb -s $serial shell getprop sys.boot_completed 2>$null
    if ($boot.Trim() -eq '1') { break }
    Start-Sleep -Seconds 2
} until ((Get-Date) -gt $deadline)
if ($boot.Trim() -ne '1') { throw 'Android boot timed out.' }
& $adb -s $serial shell input keyevent 82
& $adb -s $serial install -r 'app\build\outputs\apk\debug\app-debug.apk'
if ($LASTEXITCODE -ne 0) { throw 'APK installation failed.' }
& $adb -s $serial shell am start -n com.example.order/.activity.LoginActivity
Write-Host 'Customer: 08192977 / 123456. Merchant: http://localhost:8081/merchant/index.html (merchant1 / 123456). Payments and refunds are simulated.'

Write-Host 'Delivery: http://localhost:8081/merchant/delivery.html (dispatcher / rider1 / rider2, password 123456; local demo only).'
