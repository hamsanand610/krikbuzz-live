[CmdletBinding()]
param([switch]$NoBrowser)

& "$PSScriptRoot\dev-start.ps1" -Restart -NoBrowser:$NoBrowser
