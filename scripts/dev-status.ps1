. "$PSScriptRoot\dev-common.ps1"
$lock = Lock-Launcher
try {
  Confirm-Cluster
  $db = Test-Database
  $llm = Get-Owner llama
  $llmReady = $llm -and $(try { (Invoke-RestMethod 'http://127.0.0.1:8091/health' -TimeoutSec 1).status -eq 'ok' } catch { $false })
  $api = Get-Owner backend
  $ui = Get-Owner frontend
  $health = $api -and (Test-Web 8080)
  $jdbc = $db -and $health -and (Test-Database -WithBackend)
  $page = $ui -and (Test-Web $ui.port -Page)
  $proxy = $page -and (Test-Web $ui.port)
  Write-Host "PostgreSQL 17 on 55432: $db (launcher-owned: $([bool](Get-Owner postgres)))"
  Write-Host "Llama.cpp on 8091: $llmReady (launcher-owned: $([bool]$llm))"
  Write-Host "Backend on 8080: $health | JDBC and Flyway: $jdbc"
  Write-Host "Frontend: $page | API proxy: $proxy"
  if ($page) { Write-Host "http://127.0.0.1:$($ui.port)/" }
} finally { $lock.Dispose() }
