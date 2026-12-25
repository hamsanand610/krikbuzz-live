# Shared by the three local launchers. No credentials are written to process state.
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$runtime = $env:KRIKBUZZ_DEV_HOME
if (!$runtime) { $runtime = Join-Path (Split-Path -Parent $root) '.krikbuzz-local\pg17' }
$runtime = (Resolve-Path -LiteralPath $runtime).Path
if ($runtime.StartsWith("$root\", [StringComparison]::OrdinalIgnoreCase)) {
  throw 'Keep the runtime outside the repository.'
}
$config = Get-Content -Raw -LiteralPath "$runtime\settings.json" | ConvertFrom-Json
$bin = Join-Path $config.PostgresHome 'pgsql\bin'
$database = Join-Path $runtime 'data'
$pidFile = Join-Path $database 'postmaster.pid'
$jdbc = 'jdbc:postgresql://127.0.0.1:55432/krikbuzz_live'
$java = Join-Path $config.JdkHome 'bin\java.exe'
$jar = 'target/live-0.1.0-SNAPSHOT.jar'
Add-Type -AssemblyName System.Net.Http
Add-Type -AssemblyName System.Security

function Lock-Launcher {
  try {
    return [IO.File]::Open("$runtime\launcher.lock", 'OpenOrCreate', 'ReadWrite', 'None')
  } catch {
    throw 'Launcher busy or runtime directory inaccessible.'
  }
}

function Assert-JarAvailable([string]$Path) {
  try {
    $handle = [IO.File]::Open($Path, 'Open', 'ReadWrite', 'None')
    $handle.Dispose()
  } catch {
    throw "JAR locked or inaccessible. Refusing to overwrite $Path."
  }
}

function Test-ExecutableJar([string]$Path) {
  Add-Type -AssemblyName System.IO.Compression.FileSystem
  $archive = [IO.Compression.ZipFile]::OpenRead($Path)
  try {
    return $null -ne $archive.GetEntry('org/springframework/boot/loader/launch/JarLauncher.class')
  } finally { $archive.Dispose() }
}

function Get-DemoCursor {
  Invoke-WithPassword 'PGPASSWORD' {
    $cursor = & "$bin\psql.exe" -X -w -At -d 'host=127.0.0.1 hostaddr=127.0.0.1 port=55432 user=krikbuzz_app dbname=krikbuzz_live connect_timeout=4' -c "SELECT last_seq FROM matches WHERE id='demo'"
    if ($LASTEXITCODE -or $cursor -notmatch '^\d+$') { throw 'Cannot verify demo cursor.' }
    return [long]$cursor
  }
}

function Test-FreePort([int]$Port) {
  $probe = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, $Port)
  $probe.ExclusiveAddressUse = $true
  try { $probe.Start(); return $true } catch { return $false } finally { $probe.Stop() }
}

function Get-Owner([string]$Service) {
  $path = "$runtime\$Service.json"
  if (!(Test-Path -LiteralPath $path)) { return }
  $record = Get-Content -Raw -LiteralPath $path | ConvertFrom-Json
  if ($record.root -ne $root -or $record.token -notmatch '^[0-9a-f]{32}$') {
    throw "Unexpected $Service state. Refusing to manage it."
  }
  try { $process = [Diagnostics.Process]::GetProcessById([int]$record.id) }
  catch [ArgumentException] { return }
  if ($process.StartTime.ToUniversalTime().Ticks.ToString() -ne $record.ticks -or
      $process.ProcessName -ne $record.name) { return }
  return $record
}

function Start-Owned([string]$Service, [string]$File, [string]$Folder, [string[]]$Options, [int]$Port) {
  $token = [guid]::NewGuid().ToString('N')
  $options = @($Options | ForEach-Object { $_.Replace('{signal}', "$runtime\$token.stop") })
  $process = Start-Process -FilePath $File -ArgumentList $options -WorkingDirectory $Folder -WindowStyle Hidden -PassThru
  $record = [ordered]@{
    root = $root
    id = $process.Id
    ticks = $process.StartTime.ToUniversalTime().Ticks.ToString()
    name = [IO.Path]::GetFileNameWithoutExtension($File)
    token = $token
    port = $Port
  }
  [IO.File]::WriteAllText("$runtime\$Service.json", ($record | ConvertTo-Json))
  $started.Add($Service)
}

function Confirm-Cluster {
  $info = & "$bin\pg_controldata.exe" $database
  if ($LASTEXITCODE -or !($info -match ('system identifier:\s+' + [regex]::Escape($config.ClusterId) + '$')) -or
      (Get-Content "$database\PG_VERSION" -Raw).Trim() -ne '17') {
    throw 'Unexpected PostgreSQL cluster.'
  }
}

function Test-ClusterStopped {
  if (!(Test-Path -LiteralPath $pidFile)) { return $true }
  # pg_ctl returns 3 for a stopped server. Leave stale PID handling to PostgreSQL.
  & "$bin\pg_ctl.exe" status -D $database | Out-Null
  return $LASTEXITCODE -eq 3
}

function Test-Postmaster([int]$Expected = 0) {
  if (!(Test-Path -LiteralPath $pidFile)) { return $false }
  $lines = @(Get-Content -LiteralPath $pidFile -TotalCount 8)
  return ($lines.Count -ge 8 -and (!$Expected -or [int]$lines[0] -eq $Expected) -and
    $lines[1].Replace('/', '\') -eq $database -and $lines[3] -eq '55432' -and
    $lines[5] -eq '127.0.0.1' -and $lines[7].Trim() -eq 'ready')
}

function Invoke-WithSigningKey([scriptblock]$Action) {
  $previous = $env:JWT_SECRET
  try {
    if (!$previous) {
      $path = Join-Path $runtime 'jwt.dpapi'
      if (!(Test-Path -LiteralPath $path)) {
        $random = [Security.Cryptography.RandomNumberGenerator]::Create()
        $bytes = [byte[]]::new(32)
        try {
          $random.GetBytes($bytes)
          $protected = [Security.Cryptography.ProtectedData]::Protect($bytes, $null, 'CurrentUser')
          $file = [IO.File]::Open($path, 'CreateNew', 'Write', 'None')
          try { $file.Write($protected, 0, $protected.Length) } finally { $file.Dispose() }
        } finally {
          $random.Dispose()
          [array]::Clear($bytes, 0, $bytes.Length)
        }
      }
      $key = [Security.Cryptography.ProtectedData]::Unprotect([IO.File]::ReadAllBytes($path), $null, 'CurrentUser')
      try { $env:JWT_SECRET = [Convert]::ToBase64String($key) }
      finally { [array]::Clear($key, 0, $key.Length) }
    }
    & $Action
  } finally { $env:JWT_SECRET = $previous }
}

function Invoke-WithPassword([string]$Key, [scriptblock]$Action) {
  $old = [Environment]::GetEnvironmentVariable($Key)
  $encrypted = [IO.File]::ReadAllBytes((Join-Path $config.PostgresHome 'app.dpapi'))
  $clear = [Security.Cryptography.ProtectedData]::Unprotect($encrypted, $null, 'CurrentUser')
  try {
    [Environment]::SetEnvironmentVariable($Key, [Text.Encoding]::UTF8.GetString($clear))
    & $Action
  } finally {
    [array]::Clear($clear, 0, $clear.Length)
    [Environment]::SetEnvironmentVariable($Key, $old)
  }
}

function Test-Database([switch]$WithBackend) {
  if (!(Test-Postmaster)) { return $false }
  $sql = "SELECT current_database()='krikbuzz_live' AND current_user='krikbuzz_app' AND current_setting('server_version_num')::int/10000=17"
  if ($WithBackend) {
    $sql += " AND to_regclass('public.flyway_schema_history') IS NOT NULL AND EXISTS (SELECT 1 FROM pg_stat_activity WHERE datname=current_database() AND usename=current_user AND application_name='krikbuzz-dev')"
  }
  return Invoke-WithPassword 'PGPASSWORD' {
    $result = & "$bin\psql.exe" -X -w -At -d 'host=127.0.0.1 hostaddr=127.0.0.1 port=55432 user=krikbuzz_app dbname=krikbuzz_live connect_timeout=4' -c $sql 2>$null
    return ($LASTEXITCODE -eq 0 -and $result -ceq 't')
  }
}

function Test-Web([int]$Port, [switch]$Page) {
  $handler = [Net.Http.HttpClientHandler]::new()
  $handler.UseProxy = $false
  $handler.AllowAutoRedirect = $false
  $client = [Net.Http.HttpClient]::new($handler)
  $client.Timeout = [TimeSpan]::FromSeconds(5)
  try {
    $url = "http://127.0.0.1:$Port/"
    if (!$Page) { $url += 'api/health' }
    $response = $client.GetAsync($url).GetAwaiter().GetResult()
    $body = $response.Content.ReadAsStringAsync().GetAwaiter().GetResult()
    if ([int]$response.StatusCode -ne 200) { return $false }
    if ($Page) { return $body.Contains('Krikbuzz Live') -and $body.Contains('/src/main.tsx') }
    return $response.Content.Headers.ContentType.MediaType -eq 'application/json' -and $body -ceq '{"status":"ok"}'
  } catch { return $false } finally { $client.Dispose() }
}

function Wait-Ready([string]$Service, [scriptblock]$Check) {
  $until = [DateTime]::UtcNow.AddSeconds(90)
  do {
    if (!(Get-Owner $Service)) { throw "$Service exited. Check local logs under $runtime." }
    if (& $Check) { return }
    Start-Sleep -Milliseconds 500
  } while ([DateTime]::UtcNow -lt $until)
  throw "$Service readiness timeout. Check local logs under $runtime."
}

function Stop-Owned([string]$Service) {
  $record = Get-Owner $Service
  if (!$record) { return }
  $process = [Diagnostics.Process]::GetProcessById($record.id)
  if ($Service -eq 'postgres') {
    Confirm-Cluster
    if (!(Test-Postmaster $record.id)) { throw 'PostgreSQL owner mismatch. No stop sent.' }
    & "$bin\pg_ctl.exe" stop -D $database -m fast -w -t 45
    if ($LASTEXITCODE) { throw 'PostgreSQL shutdown failed.' }
  } elseif ($Service -eq 'llama') {
    Stop-Process -Id $record.id -ErrorAction SilentlyContinue
  } else {
    $signal = "$runtime\$($record.token).stop"
    [IO.File]::WriteAllText($signal, '')
  }
  if (!$process.WaitForExit(45000)) { throw "$Service shutdown timed out. No forced termination." }
  if ($Service -ne 'postgres' -and $Service -ne 'llama') { Remove-Item -LiteralPath $signal }
  Remove-Item -LiteralPath "$runtime\$Service.json"
  Write-Host "Stopped $Service."
}
