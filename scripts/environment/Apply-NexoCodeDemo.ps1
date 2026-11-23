param(
    [string]$Python = 'python',
    [string]$Period = '2026-07-01'
)

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $root

if (-not (Test-Path 'backend/.env')) {
    throw 'Configure backend/.env antes de aplicar a demonstracao.'
}

function Assert-Exit([string]$Step) {
    if ($LASTEXITCODE -ne 0) { throw "$Step falhou (codigo $LASTEXITCODE)." }
}

function Apply-Sql([string]$File) {
    Get-Content -LiteralPath $File -Raw | docker compose --env-file backend/.env exec -T postgres sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"'
    Assert-Exit "Aplicacao de $File"
}

docker compose --env-file backend/.env up -d --build postgres backend bff
Assert-Exit 'Inicializacao dos servicos'

Apply-Sql 'scripts/environment/nexocode-data-analytics-tasks-demo.sql'
Apply-Sql 'scripts/environment/manager-personal-tasks-demo.sql'
Apply-Sql 'scripts/environment/nexocode-demo-accounts.sql'
Apply-Sql 'scripts/environment/manager-utility-demo.sql'
Apply-Sql 'scripts/environment/seed-variantes-aprendizado-demo.sql'
Apply-Sql 'scripts/environment/seed-sui405-demo.sql'

$output = Join-Path $env:TEMP ('maestro-perfis-' + [guid]::NewGuid().ToString('N') + '.sql')
try {
    & $Python 'sprints/Sprint4/SUI-377/publicar_perfis_eixos.py' --through-period $Period --output $output
    Assert-Exit 'Geracao dos perfis por eixos'
    docker compose --env-file backend/.env cp $output postgres:/tmp/maestro-perfis-eixos.sql
    Assert-Exit 'Copia dos perfis'
    docker compose --env-file backend/.env exec -T postgres sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -f /tmp/maestro-perfis-eixos.sql'
    Assert-Exit 'Publicacao dos perfis'
} finally {
    if (Test-Path -LiteralPath $output) { Remove-Item -LiteralPath $output }
}

$containerId = (docker compose --env-file backend/.env run -d --no-deps --rm `
    -e MAESTRO_RECOMMENDATIONS_PUBLISH=true `
    -e "MAESTRO_RECOMMENDATIONS_PERIOD=$Period" backend `
    --spring.main.web-application-type=none `
    --finops.alertas.agendamento-habilitado=false | Select-Object -Last 1).Trim()
Assert-Exit 'Inicio da publicacao das recomendacoes'
if (-not $containerId) { throw 'O container de publicacao nao retornou identificador.' }
try {
    $published = $false
    for ($attempt = 0; $attempt -lt 120; $attempt++) {
        Start-Sleep -Seconds 3
        $logs = docker logs $containerId 2>&1 | Out-String
        if ($logs.Contains('Snapshots inseridos:')) { $published = $true; break }
        if ($logs.Contains('Application run failed') -or $logs.Contains('ERROR')) { throw "Publicacao falhou. Confira: docker logs $containerId" }
    }
    if (-not $published) { throw "Publicacao nao confirmou conclusao em 6 minutos. Ultimos logs:`n$(docker logs --tail 80 $containerId 2>&1 | Out-String)" }
} finally {
    docker stop $containerId | Out-Null
}

@'
SELECT 'tarefas', count(*) FROM work_task_outcomes WHERE company_id = 'C01';
SELECT 'perfis', count(*) FROM ai_usage_profile_snapshots
WHERE company_id = 'C01' AND model_version = 'sui376-eixos-2.0.0';
SELECT 'recomendacoes', count(*) FROM ai_recommendation_snapshots;
SELECT 'alerta_risco', count(*) FROM ai_governance_alerts
WHERE alert_id = '40500000-0000-4000-8000-000000000001';
SELECT 'alerta_orcamento', count(*) FROM finops_alerts
WHERE alert_id = 'sui405-orcamento-2026-07' AND alert_status = 'ATIVO';
'@ | docker compose --env-file backend/.env exec -T postgres sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -At'
Assert-Exit 'Verificacao final'
Write-Host 'Demonstracao NexoCode aplicada. As tres contas usam a senha do AUTH_BOOTSTRAP_ADMIN_PASSWORD local.'
