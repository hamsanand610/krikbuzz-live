#Requires -Version 7.4
# Run inside the private PostgreSQL 17 launcher's command block.
[CmdletBinding()]
param(
  [string]$JdkHome = $env:JAVA_HOME,
  [ValidateRange(0, 300)][int]$PreviewSeconds = 0
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$backend = Join-Path $root 'backend'
$frontend = Join-Path $root 'frontend'
$jar = Join-Path $backend 'target/live-0.1.0-SNAPSHOT.jar'
if (!$JdkHome -or !(Test-Path "$JdkHome/bin/java.exe") -or !(Test-Path $jar) -or
    !(Test-Path "$frontend/dist/index.html") -or !(Test-Path "$frontend/node_modules/vite/bin/vite.js")) {
  throw 'Provide JdkHome and build both projects before verification.'
}

if ($env:SPRING_DATASOURCE_URL -cne 'jdbc:postgresql://127.0.0.1:55432/krikbuzz_live' -or
    $env:SPRING_DATASOURCE_USERNAME -cne 'krikbuzz_app' -or !$env:SPRING_DATASOURCE_PASSWORD) {
  throw 'Run inside the dedicated Krikbuzz PostgreSQL launcher.'
}

function Invoke-ProjectQuery([string]$Query) {
  $answer = & psql.exe -X -w -h 127.0.0.1 -p 55432 -U krikbuzz_app -d krikbuzz_live -At -c $Query
  if ($LASTEXITCODE) { throw 'Project database check failed.' }
  return $answer
}

$check = Invoke-ProjectQuery "SELECT current_setting('server_version_num')::int / 10000, current_database(), current_user"
if ($check -cne '17|krikbuzz_live|krikbuzz_app') { throw 'Unexpected database identity.' }
foreach ($port in 8080, 5173) {
  $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, $port)
  $listener.ExclusiveAddressUse = $true
  try { $listener.Start() } finally { $listener.Stop() }
}

function Wait-ForResponse([System.Diagnostics.Process]$Process, [string]$Url) {
  $deadline = [DateTime]::UtcNow.AddSeconds(90)
  while ([DateTime]::UtcNow -lt $deadline) {
    if ($Process.HasExited) { throw "Process stopped before serving $Url" }
    try {
      return Invoke-WebRequest -Uri $Url -NoProxy -MaximumRedirection 0 -TimeoutSec 15 -SkipHttpErrorCheck
    } catch [System.Net.Http.HttpRequestException], [System.OperationCanceledException] {
      Start-Sleep -Milliseconds 400
    }
  }
  throw "No response from $Url"
}

function Assert-Health([System.Diagnostics.Process]$Process, [int]$Port) {
  $response = Wait-ForResponse $Process "http://127.0.0.1:$Port/api/health"
  if ($response.StatusCode -ne 200 -or $response.Content -cne '{"status":"ok"}' -or
      $response.Headers['Content-Type'][0] -notmatch '^application/json\b') {
    throw "Unexpected health response on port $Port."
  }
  Write-Host "Port $Port returned HTTP 200 and the exact health JSON."
}

$api = $null
$ui = $null
$logs = [IO.Directory]::CreateTempSubdirectory('krikbuzz-verify-').FullName
try {
  . "$PSScriptRoot\dev-common.ps1"
  $api = Invoke-WithSigningKey {
    Start-Process -FilePath "$JdkHome/bin/java.exe" -WorkingDirectory $backend -WindowStyle Hidden -PassThru `
    -ArgumentList @('-Xmx320m', '-jar', 'target/live-0.1.0-SNAPSHOT.jar', '--server.address=127.0.0.1', '--server.port=8080',
      '--spring.datasource.hikari.data-source-properties.ApplicationName=krikbuzz-verify') `
    -Environment @{PGPASSWORD=$null} -RedirectStandardOutput "$logs/app.log" -RedirectStandardError "$logs/app.err"
  }
  Assert-Health $api 8080
  $connected = Invoke-ProjectQuery "SELECT EXISTS (SELECT 1 FROM pg_stat_activity WHERE datname=current_database() AND usename=current_user AND application_name='krikbuzz-verify'), to_regclass('public.flyway_schema_history') IS NOT NULL"
  if ($connected -cne 't|t') { throw 'JDBC session or Flyway history not detected.' }
  Write-Host 'PostgreSQL 17 connection and Flyway history verified.'

  $ui = Start-Process -FilePath 'node.exe' -WorkingDirectory $frontend -WindowStyle Hidden -PassThru `
    -ArgumentList @('node_modules/vite/bin/vite.js', 'preview', '--host', '127.0.0.1', '--port', '5173', '--strictPort') `
    -Environment @{JWT_SECRET=$null; PGPASSWORD=$null; SPRING_DATASOURCE_PASSWORD=$null; SPRING_DATASOURCE_USERNAME=$null; SPRING_DATASOURCE_URL=$null} `
    -RedirectStandardOutput "$logs/vite.log" -RedirectStandardError "$logs/vite.err"
  $page = Wait-ForResponse $ui 'http://127.0.0.1:5173/'
  if ($page.StatusCode -ne 200 -or $page.Content -notmatch 'Krikbuzz Live') { throw 'Unexpected preview page.' }
  Assert-Health $ui 5173
  if ($PreviewSeconds) {
    Write-Host "Preview available on http://127.0.0.1:5173 for $PreviewSeconds seconds."
    Start-Sleep -Seconds $PreviewSeconds
  }
} catch {
  Write-Warning "Inspect the private process logs in $logs"
  throw
} finally {
  foreach ($child in $ui, $api) {
    if ($child -and !$child.HasExited) {
      $child.Kill()
      $child.WaitForExit()
    }
  }
}
