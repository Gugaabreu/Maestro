[CmdletBinding()]
param([string]$OutputPath = 'artifacts/smoke/mvp-metrics-e2e-baseline.json')
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$output = if ([IO.Path]::IsPathRooted($OutputPath)) { $OutputPath } else { Join-Path $root $OutputPath }

function New-Metric($id, $value, $unit, $status = 'CONCLUSIVO', $tolerance = 0.00000001) {
    [ordered]@{ metricId = $id; value = $value; unit = $unit; status = $status; tolerance = $tolerance }
}
function New-Metrics($scope) {
    $values = switch ($scope) {
        DEMO { @(40, 100, 15, 87.5, 10, 0.25, 50, 20, 0, 500) }
        MANAGER { @(30, 100, 15, 100, $null, $null, $null, $null, 0, 666.66666667) }
        COLLABORATOR { @(20, 100, 15, 100, $null, $null, $null, $null, 0, 500) }
        INCOMPLETE { @(10, 100, 15, 100, $null, $null, $null, $null, 0, 0) }
    }
    $units = @('CHAMADAS','PERCENTUAL','TOKENS_POR_CHAMADA','PERCENTUAL','USD','USD_POR_CHAMADA',
        'PERCENTUAL','PERCENTUAL_CUSTO_SEM_MODELO','PERCENTUAL_E_CHAMADAS','EVENTOS_POR_10000_CHAMADAS')
    0..9 | ForEach-Object {
        $status = if ($_ -in 4..7 -and $null -eq $values[$_]) { 'INCONCLUSIVO' } else { 'CONCLUSIVO' }
        New-Metric ('MET-{0:D2}' -f ($_ + 1)) $values[$_] $units[$_] $status $(if ($_ -eq 0) { 0 } else { 0.00000001 })
    }
}
function New-Scenario($filters, $scope) {
    [ordered]@{
        period = [ordered]@{ selected='MONTHLY'; from='2026-07-01T00:00:00'; toExclusive='2026-08-01T00:00:00' }
        filters = $filters
        metrics = @(New-Metrics $scope)
    }
}
$baseline = [ordered]@{
    source = 'SUI-360 controlled fixture independently derived from mvp-metrics-e2e-fixture.sql'
    periodReference = '2026-07'
    scenarios = [ordered]@{
        platformAdminDemo = New-Scenario ([ordered]@{companyId='E2E-DEMO';period='MONTHLY'}) DEMO
        tenantAdminDashboard = New-Scenario ([ordered]@{period='MONTHLY'}) DEMO
        managerDashboard = New-Scenario ([ordered]@{period='MONTHLY'}) MANAGER
        collaboratorDashboard = New-Scenario ([ordered]@{period='MONTHLY'}) COLLABORATOR
        incompleteDataDashboard = New-Scenario ([ordered]@{companyId='E2E-INCOMPLETE';period='MONTHLY'}) INCOMPLETE
    }
}
$directory = Split-Path -Parent $output
if ($directory) { New-Item -ItemType Directory -Path $directory -Force | Out-Null }
$baseline | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath $output -Encoding utf8NoBOM
[pscustomobject]@{ status='CREATED'; path=$output; scenarios=5; metricsPerScenario=10 }
