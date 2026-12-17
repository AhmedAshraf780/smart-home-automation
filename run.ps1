$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
if (!$env:DB_URL) { $env:DB_URL = 'jdbc:postgresql://localhost:5432/smart_home_final' }
if (!$env:DB_USERNAME) { $env:DB_USERNAME = 'postgres' }
$prompted = !$env:DB_PASSWORD
if ($prompted) {
    $secure = Read-Host 'PostgreSQL password' -AsSecureString
    $env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', $secure).Password
}
try {
    .\mvnw.cmd spring-boot:run
    if ($LASTEXITCODE -ne 0) { throw 'Application startup failed' }
} finally {
    if ($prompted) { Remove-Item Env:DB_PASSWORD -ErrorAction SilentlyContinue }
}
