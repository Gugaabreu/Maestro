Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'MvpReconciliation.ps1')

function New-Metrics([double]$FirstValue = 10) {
    @(
        1..10 | ForEach-Object {
            if ($_ -eq 2) {
                [pscustomobject]@{ metricId = 'MET-02'; value = $null; unit = 'PERCENTUAL'; status = 'INCONCLUSIVO'; tolerance = 0 }
            } elseif ($_ -eq 3) {
                [pscustomobject]@{ metricId = 'MET-03'; value = $null; unit = $null; status = 'AUSENTE'; tolerance = 0 }
            } else {
                [pscustomobject]@{ metricId = 'MET-{0:D2}' -f $_; value = $(if ($_ -eq 1) { $FirstValue } else { $_ }); unit = 'TEST'; status = 'CONCLUSIVO'; tolerance = $(if ($_ -eq 1) { 0.5 } else { 0 }) }
            }
        }
    )
}

function New-Expected([double]$FirstValue = 10) {
    [pscustomobject]@{
        period = [pscustomobject]@{ selected = 'BIMONTHLY'; from = '2026-08-01'; toExclusive = '2026-10-01' }
        filters = [pscustomobject]@{ companyId = 'COMP-1'; period = 'BIMONTHLY' }
        metrics = New-Metrics -FirstValue $FirstValue
    }
}

function New-Obtained([double]$FirstValue = 10) {
    $metrics = @(New-Metrics -FirstValue $FirstValue | ForEach-Object {
        [ordered]@{ metricId = $_.metricId; value = $_.value; unit = $_.unit; status = $_.status; coverage = $null }
    })
    [ordered]@{
        period = [ordered]@{ selected = 'BIMONTHLY'; from = '2026-08-01'; toExclusive = '2026-10-01' }
        filters = [ordered]@{ companyId = 'COMP-1'; period = 'BIMONTHLY' }
        obtained = $metrics
        expected = 'pending'
        reconciliation = 'PENDING_SUI_372_AND_S3_8_COMPARISON'
    }
}

function Assert-Rejected([scriptblock]$Action, [string]$Scenario) {
    $rejected = $false
    try { & $Action } catch { $rejected = $true }
    if (-not $rejected) { throw "O reconciliador aceitou indevidamente: $Scenario" }
}

$exact = New-Obtained
Compare-MvpReconciliationScenario -Name 'exact' -Expected (New-Expected) -Obtained $exact
if ($exact.reconciliation -ne 'MATCHED_S3_8' -or @($exact.comparisons | Where-Object { -not $_.matched }).Count) {
    throw 'A comparacao exata, inconclusiva e ausente nao foi aprovada.'
}

$withinTolerance = New-Obtained -FirstValue 10.4
Compare-MvpReconciliationScenario -Name 'tolerance' -Expected (New-Expected) -Obtained $withinTolerance

Assert-Rejected { Compare-MvpReconciliationScenario -Name 'outside-tolerance' -Expected (New-Expected) -Obtained (New-Obtained -FirstValue 10.6) } 'valor fora da tolerancia'

$wrongUnit = New-Obtained
$wrongUnit.obtained[0].unit = 'OUTRA_UNIDADE'
Assert-Rejected { Compare-MvpReconciliationScenario -Name 'unit' -Expected (New-Expected) -Obtained $wrongUnit } 'unidade divergente'

$wrongPeriod = New-Obtained
$wrongPeriod.period.from = '2026-07-01'
Assert-Rejected { Compare-MvpReconciliationScenario -Name 'period' -Expected (New-Expected) -Obtained $wrongPeriod } 'periodo divergente'

$wrongFilter = New-Obtained
$wrongFilter.filters.companyId = 'COMP-2'
Assert-Rejected { Compare-MvpReconciliationScenario -Name 'filter' -Expected (New-Expected) -Obtained $wrongFilter } 'filtro divergente'

$unexpectedValue = New-Obtained
$unexpectedValue.obtained[1].status = 'CONCLUSIVO'
$unexpectedValue.obtained[1].value = 0
Assert-Rejected { Compare-MvpReconciliationScenario -Name 'inconclusive' -Expected (New-Expected) -Obtained $unexpectedValue } 'inconclusivo esperado'

$unexpectedAbsence = New-Obtained
$unexpectedAbsence.obtained[0].status = 'AUSENTE'
$unexpectedAbsence.obtained[0].value = $null
$unexpectedAbsence.obtained[0].unit = $null
Assert-Rejected { Compare-MvpReconciliationScenario -Name 'absence' -Expected (New-Expected) -Obtained $unexpectedAbsence } 'ausencia inesperada'

'MVP reconciliation contract tests passed.'
