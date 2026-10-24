Set-StrictMode -Version Latest

function Compare-MvpReconciliationScenario {
    param(
        [Parameter(Mandatory)][string]$Name,
        [Parameter(Mandatory)]$Expected,
        [Parameter(Mandatory)][System.Collections.IDictionary]$Obtained
    )

    if ($null -eq $Expected -or $null -eq $Expected.metrics -or (@($Expected.metrics)).Count -ne 10) {
        throw "O baseline S3.8 nao possui dez metricas para o cenario $Name."
    }
    if ($Expected.period.selected -ne $Obtained.period.selected `
        -or $Expected.period.from -ne $Obtained.period.from `
        -or $Expected.period.toExclusive -ne $Obtained.period.toExclusive) {
        throw "O periodo obtido no cenario $Name nao coincide com o baseline S3.8."
    }
    $expectedFilters = @($Expected.filters.PSObject.Properties)
    $obtainedFilters = @($Obtained.filters.Keys)
    if ($expectedFilters.Count -ne $obtainedFilters.Count) {
        throw "Os filtros obtidos no cenario $Name nao coincidem com o baseline S3.8."
    }
    foreach ($filter in $expectedFilters) {
        if (-not $Obtained.filters.Contains($filter.Name) -or [string]$Obtained.filters[$filter.Name] -ne [string]$filter.Value) {
            throw "O filtro $($filter.Name) do cenario $Name nao coincide com o baseline S3.8."
        }
    }

    $expectedIds = @($Expected.metrics | ForEach-Object { $_.metricId } | Sort-Object -Unique)
    $requiredIds = @(1..10 | ForEach-Object { 'MET-{0:D2}' -f $_ })
    if ($expectedIds.Count -ne 10 -or (Compare-Object $expectedIds $requiredIds)) {
        throw "O baseline S3.8 do cenario $Name deve conter exatamente MET-01 a MET-10."
    }

    $comparisons = @()
    foreach ($expectedMetric in @($Expected.metrics)) {
        $actualMetric = @($Obtained.obtained | Where-Object { $_.metricId -eq $expectedMetric.metricId })
        if ($actualMetric.Count -ne 1) {
            throw "A metrica $($expectedMetric.metricId) nao foi obtida uma unica vez no cenario $Name."
        }
        $actualMetric = $actualMetric[0]
        $toleranceProperty = $expectedMetric.PSObject.Properties['tolerance']
        $tolerance = if ($null -eq $toleranceProperty -or $null -eq $toleranceProperty.Value) { 0.0 } else { [double]$toleranceProperty.Value }
        if ($tolerance -lt 0) { throw "A tolerancia de $($expectedMetric.metricId) nao pode ser negativa." }
        if ($expectedMetric.status -notin @('CONCLUSIVO', 'INCONCLUSIVO', 'AUSENTE')) {
            throw "O baseline S3.8 possui estado desconhecido para $($expectedMetric.metricId)."
        }
        $matchesContract = $actualMetric.unit -eq $expectedMetric.unit -and $actualMetric.status -eq $expectedMetric.status
        $difference = $null
        $matchesValue = if ($expectedMetric.status -in @('INCONCLUSIVO', 'AUSENTE')) {
            $null -eq $expectedMetric.value -and $null -eq $actualMetric.value
        } elseif ($null -eq $expectedMetric.value -or $null -eq $actualMetric.value) {
            $false
        } else {
            $difference = [math]::Abs([double]$actualMetric.value - [double]$expectedMetric.value)
            $difference -le $tolerance
        }
        $matched = $matchesContract -and $matchesValue
        $comparisons += [ordered]@{
            metricId = $expectedMetric.metricId
            expected = [ordered]@{ value = $expectedMetric.value; unit = $expectedMetric.unit; status = $expectedMetric.status; tolerance = $tolerance }
            obtained = [ordered]@{ value = $actualMetric.value; unit = $actualMetric.unit; status = $actualMetric.status }
            difference = $difference
            matched = $matched
        }
        if (-not $matched) {
            throw "A metrica $($expectedMetric.metricId) do cenario $Name divergiu do baseline S3.8."
        }
    }
    $Obtained.expected = @($Expected.metrics)
    $Obtained.comparisons = $comparisons
    $Obtained.reconciliation = 'MATCHED_S3_8'
}

function Invoke-MvpReconciliationBaseline {
    param(
        [Parameter(Mandatory)][string]$BaselinePath,
        [Parameter(Mandatory)][System.Collections.IDictionary]$Scenarios
    )

    if (-not (Test-Path -LiteralPath $BaselinePath -PathType Leaf)) {
        throw "Baseline S3.8 nao encontrado: $BaselinePath"
    }
    try { $baseline = Get-Content -LiteralPath $BaselinePath -Raw | ConvertFrom-Json } catch {
        throw 'O baseline S3.8 nao possui JSON valido.'
    }
    foreach ($name in @('platformAdminDemo', 'tenantAdminDashboard', 'managerDashboard', 'collaboratorDashboard', 'incompleteDataDashboard')) {
        Compare-MvpReconciliationScenario -Name $name -Expected $baseline.scenarios.$name -Obtained $Scenarios[$name]
    }
}
