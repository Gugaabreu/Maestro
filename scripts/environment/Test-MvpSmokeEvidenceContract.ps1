Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$validator = Join-Path $PSScriptRoot 'Test-MvpSmokeEvidence.ps1'
$temporary = Join-Path ([IO.Path]::GetTempPath()) "mvp-evidence-$([guid]::NewGuid().ToString('N')).json"

try {
    $metrics = 1..11 | ForEach-Object {
        [ordered]@{
            metricId = 'MET-{0:D2}' -f $_; value = $_; unit = 'TEST'; status = 'CONCLUSIVO'
            coverage = [ordered]@{ total = 1; comDadosObrigatorios = 1; percentual = 100; completa = $true }
        }
    }
    $dashboard = [ordered]@{
        user = 'alias'; profile = 'PROFILE'; period = @{ selected = 'BIMONTHLY'; from = '2026-01-01'; toExclusive = '2026-03-01' }
        filters = @{}; expected = 'baseline'; obtained = $metrics
        reconciliation = 'PENDING_SUI_372_AND_S3_8_COMPARISON'
    }
    $denied = [ordered]@{ expected = 403; obtained = 403 }
    $evidence = [ordered]@{
        status = 'BLOCKED'; runId = 'test'; executedAtUtc = '2026-10-22T00:00:00Z'
        scenarios = [ordered]@{
            platformAdminDemo = $dashboard; tenantAdminDashboard = $dashboard
            managerDashboard = $dashboard; collaboratorDashboard = $dashboard
            incompleteDataDashboard = $dashboard
            crossTenantDenied = $denied; crossDepartmentDenied = $denied; crossUserDenied = $denied
        }
    }
    $evidence | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath $temporary -Encoding utf8NoBOM
    $result = & $validator -EvidencePath $temporary
    if ($result.status -ne 'VALID' -or $result.pendingReconciliations -ne 5) {
        throw 'O validador nao aceitou a evidencia BLOCKED valida.'
    }

    $evidence.status = 'SUCCESS'
    $evidence | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath $temporary -Encoding utf8NoBOM
    $rejected = $false
    try { & $validator -EvidencePath $temporary | Out-Null } catch { $rejected = $true }
    if (-not $rejected) { throw 'O validador aceitou SUCCESS com reconciliacao pendente.' }

    $evidence.status = 'BLOCKED'
    $evidence.scenarios.platformAdminDemo.obtained[10].metricId = 'MET-99'
    $evidence | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath $temporary -Encoding utf8NoBOM
    $rejected = $false
    try { & $validator -EvidencePath $temporary | Out-Null } catch { $rejected = $true }
    if (-not $rejected) { throw 'O validador aceitou identificador de metrica fora de MET-01 a MET-11.' }

    $evidence.scenarios.platformAdminDemo.obtained[10].metricId = 'MET-11'
    $evidence.scenarios.platformAdminDemo.obtained[0].status = 'CONCLUSIVO'
    $evidence.scenarios.platformAdminDemo.obtained[0].value = $null
    $evidence | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath $temporary -Encoding utf8NoBOM
    $rejected = $false
    try { & $validator -EvidencePath $temporary | Out-Null } catch { $rejected = $true }
    if (-not $rejected) { throw 'O validador aceitou metrica conclusiva sem valor.' }

    $evidence.scenarios.platformAdminDemo.obtained[0].value = 1
    foreach ($name in @('platformAdminDemo', 'tenantAdminDashboard', 'managerDashboard', 'collaboratorDashboard', 'incompleteDataDashboard')) {
        $evidence.scenarios.$name.reconciliation = 'MATCHED_S3_8'
    }
    $evidence.status = 'SUCCESS'
    $evidence | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath $temporary -Encoding utf8NoBOM
    $rejected = $false
    try { & $validator -EvidencePath $temporary | Out-Null } catch { $rejected = $true }
    if (-not $rejected) { throw 'O validador aceitou MATCHED_S3_8 sem comparacoes comprovadas.' }

    'MVP smoke evidence contract tests passed.'
} finally {
    Remove-Item -LiteralPath $temporary -Force -ErrorAction SilentlyContinue
}
