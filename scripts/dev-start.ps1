[CmdletBinding()]
param([switch]$NoBrowser, [switch]$Restart)

. "$PSScriptRoot\dev-common.ps1"
$lock = Lock-Launcher
$started = [Collections.Generic.List[string]]::new()
$saved = @{}
try {
  foreach ($item in Get-ChildItem Env: | Where-Object Name -Match '^(PG|SPRING_|JWT_SECRET|GEMINI_API_KEY|AI_API_KEY|VITE_API_BASE_URL)') {
    $saved[$item.Name] = $item.Value
    [Environment]::SetEnvironmentVariable($item.Name, $null)
  }
  $node = (Get-Command node.exe -CommandType Application | Select-Object -First 1).Source
  foreach ($file in @($java, "$root\frontend\node_modules\vite\bin\vite.js",
      "$bin\postgres.exe", "$bin\pg_ctl.exe", "$bin\psql.exe", "$($config.PostgresHome)\app.dpapi")) {
    if (!(Test-Path -LiteralPath $file -PathType Leaf)) { throw "Required file missing: $file" }
  }
  if (!(Select-String -LiteralPath "$($config.JdkHome)\release" -Pattern '^JAVA_VERSION="25[."]' -Quiet)) {
    throw 'Select JDK 25 in the private settings.'
  }
  Confirm-Cluster
  if ($Restart) {
    # Keep the persistent cluster online throughout a development restart.
    Stop-Owned frontend
    Stop-Owned backend
  }
  $db = Get-Owner postgres
  $llm = Get-Owner llama
  $api = Get-Owner backend
  $ui = Get-Owner frontend
  $llamaExe = Join-Path (Split-Path -Parent $runtime) 'llm\llama-cpp\llama-server.exe'
  $llamaModel = Join-Path (Split-Path -Parent $runtime) 'llm\models\qwen2.5-0.5b-instruct-q4_k_m.gguf'
  $artifact = Get-Item -LiteralPath "$root\backend\$jar" -ErrorAction SilentlyContinue
  $inputs = @(Get-Item "$root\backend\pom.xml") + @(Get-ChildItem "$root\backend\src\main" -File -Recurse)
  if (!$artifact -or !(Test-ExecutableJar $artifact.FullName) -or ($inputs | Where-Object LastWriteTimeUtc -gt $artifact.LastWriteTimeUtc)) {
    if ($api) { throw 'Backend sources changed. Stop the local stack first and start again.' }
    if ($artifact) { Assert-JarAvailable $artifact.FullName }
    $previousJava = $env:JAVA_HOME
    try {
      $env:JAVA_HOME = $config.JdkHome
      & "$root\backend\mvnw.cmd" -o -B -ntp clean verify
      if ($LASTEXITCODE) { throw 'Offline backend build failed.' }
    } finally { $env:JAVA_HOME = $previousJava }
  }
  if (!$api -and !(Test-FreePort 8080)) { throw 'Port 8080 is in use. No process stopped.' }
  if (!$ui) {
    $port = 5173
    while ($port -lt 5183 -and !(Test-FreePort $port)) { $port++ }
    if ($port -eq 5183) { throw 'No free frontend port in 5173-5182.' }
  } else { $port = $ui.port }

  if (!$db -and (Test-ClusterStopped)) {
    if (!(Test-FreePort 55432)) { throw 'Port 55432 is in use. No process stopped.' }
    $options = @('-D', ('"' + $database + '"'), '-h', '127.0.0.1', '-p', '55432',
      '-c', 'logging_collector=on', '-c', 'log_statement=none')
    Start-Owned postgres "$bin\postgres.exe" $runtime $options 55432
    $db = Get-Owner postgres
  }
  if ($db) { Wait-Ready postgres { Test-Postmaster $db.id } }
  if (!(Test-Database)) { throw 'Dedicated PostgreSQL identity or authentication check failed.' }

  if (!$llm -and (Test-Path -LiteralPath $llamaExe -PathType Leaf) -and (Test-Path -LiteralPath $llamaModel -PathType Leaf) -and (Test-FreePort 8091)) {
    Start-Owned llama $llamaExe (Split-Path -Parent $llamaExe) @(
      '-m', ('"' + $llamaModel + '"'), '--host', '127.0.0.1', '--port', '8091', '-t', '4', '-c', '1024', '--no-webui'
    ) 8091
    Wait-Ready llama {
      try { (Invoke-RestMethod 'http://127.0.0.1:8091/health' -TimeoutSec 1).status -eq 'ok' } catch { $false }
    }
  }
  if (!$api) {
    # Maven can now replace its own output while the application is running.
    $runJar = Join-Path $runtime 'krikbuzz-dev.jar'
    if (Test-Path -LiteralPath $runJar) { Assert-JarAvailable $runJar }
    Copy-Item -LiteralPath "$root\backend\$jar" -Destination $runJar -Force
    $options = @('-Xmx384m', '-jar', ('"' + $runJar + '"'), '--spring.profiles.active=local-dev',
      '--server.address=127.0.0.1', '--server.port=8080', '"--krikbuzz.stop-file={signal}"',
      '--logging.file.name=backend.log',
      "--spring.datasource.url=$jdbc", '--spring.datasource.username=krikbuzz_app',
      '--spring.datasource.hikari.data-source-properties.ApplicationName=krikbuzz-dev')
    Invoke-WithPassword 'SPRING_DATASOURCE_PASSWORD' {
      try {
        $env:JWT_SECRET = $saved['JWT_SECRET']
        $env:GEMINI_API_KEY = $saved['GEMINI_API_KEY']
        Invoke-WithSigningKey { Start-Owned backend $java $runtime $options 8080 }
      } finally { $env:JWT_SECRET = $null; $env:GEMINI_API_KEY = $null }
    }
  }
  Wait-Ready backend { Test-Web 8080 }
  if (!(Test-Database -WithBackend)) { throw 'Active application JDBC session or Flyway history missing.' }
  $before = Get-DemoCursor
  Wait-Ready backend { (Get-DemoCursor) -gt $before }
  if (!$ui) {
    Start-Owned frontend $node "$root\frontend" @('scripts/dev.mjs', '"{signal}"', "$port") $port
  }
  Wait-Ready frontend { (Test-Web $port -Page) -and (Test-Web $port) }
  $url = "http://127.0.0.1:$port/"
  Write-Host "PostgreSQL 17 ready on 127.0.0.1:55432. JDBC and Flyway verified."
  Write-Host "Backend http://127.0.0.1:8080/api/health"
  Write-Host "Frontend $url"
} catch {
  foreach ($name in 'frontend', 'backend', 'llama', 'postgres') {
    if ($started.Contains($name)) { Stop-Owned $name }
  }
  throw
} finally {
  foreach ($name in $saved.Keys) { [Environment]::SetEnvironmentVariable($name, $saved[$name]) }
  $lock.Dispose()
}
if (!$NoBrowser) {
  try { Start-Process -FilePath $url } catch { Write-Warning "Open $url in your browser." }
}
