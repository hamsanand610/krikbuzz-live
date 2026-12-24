# Run from a Windows PowerShell or PowerShell 7 terminal with network access.
[CmdletBinding()]
param([string]$JdkHome = $env:JAVA_HOME)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$oldJava = $env:JAVA_HOME
$oldPath = $env:Path
$failures = @()

function Invoke-BuildStep {
  param([string]$Tool, [string[]]$Arguments)
  & $Tool @Arguments
  if ($LASTEXITCODE -ne 0) {
    throw "$Tool $($Arguments -join ' ') failed (exit $LASTEXITCODE)."
  }
}

Push-Location -LiteralPath $root
try {
  try {
    Set-Location -LiteralPath (Join-Path $root 'frontend')
    Invoke-BuildStep 'npm.cmd' @('ci', '--registry=https://registry.npmjs.org/', '--ignore-scripts', '--no-fund', '--engine-strict')
    Invoke-BuildStep 'npm.cmd' @('test')
    Invoke-BuildStep 'npm.cmd' @('run', 'build')
  } catch {
    $failures += "Frontend failed. $($_.Exception.Message)"
  }

  try {
    Set-Location -LiteralPath (Join-Path $root 'backend')
    if ($JdkHome) {
      $env:JAVA_HOME = (Resolve-Path -LiteralPath $JdkHome).Path
      $env:Path = "$env:JAVA_HOME\bin;$oldPath"
    }
    $version = & javac.exe -version
    if ($LASTEXITCODE -ne 0 -or $version -notmatch '^javac 25(\.|$)') {
      throw 'Pass -JdkHome pointing to your JDK 25 folder.'
    }
    Invoke-BuildStep '.\mvnw.cmd' @('-B', '-ntp', 'verify')
  } catch {
    $failures += "Backend failed. $($_.Exception.Message)"
  }
} finally {
  $env:JAVA_HOME = $oldJava
  $env:Path = $oldPath
  Pop-Location
}

if ($failures.Count) {
  throw ($failures -join [Environment]::NewLine)
}
Write-Host 'Frontend tests, production build and Maven verification passed.'
