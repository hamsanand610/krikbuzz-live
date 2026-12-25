. "$PSScriptRoot\dev-common.ps1"
$lock = Lock-Launcher
try {
  foreach ($service in 'frontend', 'backend', 'llama', 'postgres') { Stop-Owned $service }
  Write-Host 'No launcher-owned services remain.'
} finally { $lock.Dispose() }
