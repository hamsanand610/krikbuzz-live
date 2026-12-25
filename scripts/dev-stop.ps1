. "$PSScriptRoot\dev-common.ps1"
$lock = Lock-Launcher
try {
  foreach ($service in 'frontend', 'backend', 'postgres') { Stop-Owned $service }
  Write-Host 'No launcher-owned services remain.'
} finally { $lock.Dispose() }
