. "$PSScriptRoot\dev-common.ps1"
$lock = Lock-Launcher
try {
  Confirm-Cluster
  $db = Test-Database
  $api = Get-Owner backend
  $ui = Get-Owner frontend
  $health = $api -and (Test-Web 8080)
  $jdbc = $db -and $health -and (Test-Database -WithBackend)
  $page = $ui -and (Test-Web $ui.port -Page)
  $proxy = $page -and (Test-Web $ui.port)
  Write-Host "PostgreSQL 17 on 55432: $db (launcher-owned: $([bool](Get-Owner postgres)))"
  Write-Host "Backend on 8080: $health | JDBC and Flyway: $jdbc"
  Write-Host "Frontend: $page | API proxy: $proxy"
  if ($page) { Write-Host "http://127.0.0.1:$($ui.port)/" }
} finally { $lock.Dispose() }
