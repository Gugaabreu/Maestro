[CmdletBinding()]
param([Parameter(Mandatory)][string]$EvidencePath)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$raw = Get-Content -LiteralPath $EvidencePath -Raw
if ($raw -match '(?i)Bearer\s+(?!\[REDACTED\])\S+' -or $raw -match 'eyJ[a-zA-Z0-9_-]{20,}\.') {
    throw 'A evidencia contem token completo ou cabecalho Bearer nao sanitizado.'
}
$evidence = $raw | ConvertFrom-Json
if ($evidence.status -notin @('SUCCESS', 'BLOCKED', 'FAILED') -or [string]::IsNullOrWhiteSpace($evidence.runId) `
    -or [string]::IsNullOrWhiteSpace($evidence.executedAtUtc) -or $null -eq $evidence.scenarios) {
    throw 'A evidencia nao possui o schema minimo obrigatorio.'
}

$dashboardNames = @('platformAdminDemo', 'tenantAdminDashboard', 'managerDashboard', 'collaboratorDashboard', 'incompleteDataDashboard')
$expectedMetricIds = @(1..11 | ForEach-Object { 'MET-{0:D2}' -f $_ })
$pending = 0
foreach ($name in $dashboardNames) {
    $scenario = $evidence.scenarios.$name
    $expectedItems = @($scenario.expected)
    $expectedIsDescription = $scenario.expected -is [string] -and `
        -not [string]::IsNullOrWhiteSpace([string]$scenario.expected)
    $expectedIsReconciledSet = $scenario.expected -isnot [string] -and `
        $expectedItems.Count -eq 11
    if ($null -eq $scenario -or [string]::IsNullOrWhiteSpace($scenario.user) `
        -or [string]::IsNullOrWhiteSpace($scenario.profile) -or $null -eq $scenario.period `
        -or $null -eq $scenario.filters -or (-not $expectedIsDescription -and -not $expectedIsReconciledSet) `
        -or (@($scenario.obtained)).Count -ne 11) {
        throw "O cenario $name nao contem perfil, periodo, filtros, esperado e onze resultados obtidos."
    }
    $ids = @($scenario.obtained | ForEach-Object { $_.metricId } | Sort-Object -Unique)
    if ($ids.Count -ne 11 -or (Compare-Object $ids $expectedMetricIds)) {
        throw "O cenario $name deve conter exatamente MET-01 a MET-11, sem ausencias ou duplicidades."
    }
    foreach ($metric in @($scenario.obtained)) {
        $absent = $metric.status -eq 'AUSENTE'
        if ($metric.status -notin @('CONCLUSIVO', 'INCONCLUSIVO', 'AUSENTE') `
            -or ($absent -and ($null -ne $metric.value -or $null -ne $metric.unit -or $null -ne $metric.coverage)) `
            -or (-not $absent -and ([string]::IsNullOrWhiteSpace($metric.unit) -or $null -eq $metric.coverage)) `
            -or (-not $absent -and ($metric.coverage.total -lt 0 `
                -or $metric.coverage.comDadosObrigatorios -lt 0 `
                -or $metric.coverage.comDadosObrigatorios -gt $metric.coverage.total)) `
            -or ($metric.status -eq 'CONCLUSIVO' -and $null -eq $metric.value) `
            -or ($metric.status -eq 'INCONCLUSIVO' -and $null -ne $metric.value)) {
            throw "A metrica $($metric.metricId) do cenario $name possui valor, unidade, estado ou cobertura invalida."
        }
    }
    if ($scenario.reconciliation -notin @('MATCHED_S3_8', 'NOT_REQUIRED_CONTRACT_ONLY') `
        -and $scenario.reconciliation -notlike 'PENDING_*') {
        throw "O cenario $name possui estado de reconciliacao desconhecido."
    }
    if ($scenario.reconciliation -eq 'MATCHED_S3_8') {
        $comparisons = @($scenario.comparisons)
        $comparisonIds = @($comparisons | ForEach-Object { $_.metricId } | Sort-Object -Unique)
        if ($comparisons.Count -ne 11 -or $comparisonIds.Count -ne 11 `
            -or (Compare-Object $comparisonIds $expectedMetricIds) `
            -or @($comparisons | Where-Object { $_.matched -ne $true -or $null -eq $_.expected -or $null -eq $_.obtained }).Count -gt 0) {
            throw "O cenario $name declarou MATCHED_S3_8 sem onze comparacoes aprovadas."
        }
    }
    if ($scenario.reconciliation -like 'PENDING_*') { $pending++ }
}

foreach ($name in @('crossTenantDenied', 'crossDepartmentDenied', 'crossUserDenied')) {
    $scenario = $evidence.scenarios.$name
    if ($null -eq $scenario -or $scenario.expected -ne 403 -or $scenario.obtained -ne 403) {
        throw "O cenario $name nao comprovou HTTP 403."
    }
}

if ($evidence.status -eq 'SUCCESS' -and $pending -gt 0) {
    throw 'Evidencia SUCCESS nao pode conter reconciliacao pendente.'
}
if ($evidence.status -eq 'BLOCKED' -and $pending -eq 0) {
    throw 'Evidencia BLOCKED deve identificar ao menos uma reconciliacao pendente.'
}

[pscustomobject]@{ status = 'VALID'; evidenceStatus = $evidence.status; pendingReconciliations = $pending }
