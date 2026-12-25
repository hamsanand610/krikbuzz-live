# Use only for a locally verified account under the operator's control.
[CmdletBinding(SupportsShouldProcess, ConfirmImpact='High')]
param([Parameter(Mandatory)][guid]$AccountId)

. "$PSScriptRoot\dev-common.ps1"
Confirm-Cluster
if (!(Test-Database)) { throw 'Expected the dedicated project database.' }
if ($PSCmdlet.ShouldProcess($AccountId, 'Promote verified FAN and revoke previous sessions')) {
  # AccountId is a strongly typed UUID, never a caller-supplied SQL expression.
  $sql = @"
WITH promoted AS (
  UPDATE accounts SET role='ADMIN' WHERE id='$AccountId' AND role='FAN' RETURNING id
), revoked AS (
  DELETE FROM access_sessions WHERE account_id IN (SELECT id FROM promoted)
)
SELECT count(*) FROM promoted
"@
  Invoke-WithPassword 'PGPASSWORD' {
    $count = & "$bin\psql.exe" -X -w -At -d 'host=127.0.0.1 hostaddr=127.0.0.1 port=55432 user=krikbuzz_app dbname=krikbuzz_live connect_timeout=4' -c $sql
    if ($LASTEXITCODE -or $count -ne '1') { throw 'No FAN account promoted.' }
  }
  Write-Host 'Admin provisioned. Sign in again.'
}
