[CmdletBinding()]
param(
    [Parameter(Mandatory)][uri]$BaseUrl,
    [Parameter(Mandatory)][ValidateRange(1, 65535)][int]$DatabasePort,
    [Parameter(Mandatory)][ValidateNotNullOrEmpty()][string]$DatabaseUser,
    [ValidateSet('sui392_app', 'sui392_app_final')][string]$DatabaseName = 'sui392_app',
    [string]$PsqlPath = 'psql'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$fixture = Join-Path $PSScriptRoot 'seed-aprendizado-demo.sql'
$reportPath = Join-Path $repositoryRoot 'artifacts/playwright/sui-392-homologacao.json'

if (-not $BaseUrl.IsLoopback -or $BaseUrl.Scheme -notin @('http', 'https') -or $BaseUrl.UserInfo) {
    throw 'Informe a URL local da homologação isolada.'
}
if ([string]::IsNullOrWhiteSpace($env:AUTH_BOOTSTRAP_ADMIN_PASSWORD)) {
    throw 'Defina AUTH_BOOTSTRAP_ADMIN_PASSWORD com a senha do bootstrap sintético no processo.'
}

$psqlArgs = @('-X', '--no-password', '-v', 'ON_ERROR_STOP=1', '-h', '127.0.0.1', '-p', $DatabasePort, '-U', $DatabaseUser, '-d', $DatabaseName)
$variables = @{
    E2E_BASE_URL = $BaseUrl.AbsoluteUri
    SUI392_TEST_EMAIL = 'c01.colaborador.sui392@example.invalid'
    SUI392_TEST_PASSWORD = $env:AUTH_BOOTSTRAP_ADMIN_PASSWORD
    SUI392_TEST_LESSON_TITLE = 'Pratique com dados fictícios'
    SUI392_TEST_CHALLENGE_EXAMPLE = 'Classificar [EXEMPLO_FICTICIO] em uma tabela.'
}
$report = [ordered]@{
    tarefa = 'SUI-392'
    commit = (& git -C $repositoryRoot rev-parse HEAD)
    alteracoesLocais = [bool](& git -C $repositoryRoot status --porcelain)
    executadoEmUtc = [DateTimeOffset]::UtcNow.ToString('o')
    status = 'FAILED'
    etapa = 'fixture'
}
$previousValues = @{}
try {
    foreach ($name in $variables.Keys) {
        $previousValues[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
        [Environment]::SetEnvironmentVariable($name, $variables[$name], 'Process')
    }

    & $PsqlPath @psqlArgs -f $fixture
    if ($LASTEXITCODE -ne 0) { throw 'Falha ao preparar a fixture no banco isolado.' }

    $report.etapa = 'playwright'
    Push-Location (Join-Path $repositoryRoot 'frontend')
    try {
        & npm.cmd run test:e2e:aprendizado
        if ($LASTEXITCODE -ne 0) { throw 'O cenário Playwright de aprendizagem falhou.' }
    } finally {
        Pop-Location
    }

    $report.etapa = 'persistencia'
    $query = @"
SELECT o.state, (SELECT COUNT(*) FROM learning_progress p WHERE p.offer_id = o.offer_id),
       string_agg(r.result, ',' ORDER BY r.attempt), f.usefulness_score
FROM learning_offers o
JOIN learning_challenge_results r ON r.offer_id = o.offer_id
JOIN learning_feedback f ON f.offer_id = o.offer_id
WHERE o.company_id = 'C01' AND o.employee_id = 'SUI392-COLABORADOR'
  AND o.lesson_id = '00000392-0000-4000-8000-000000000002'
GROUP BY o.offer_id, o.state, f.usefulness_score;
"@
    $persisted = @(& $PsqlPath @psqlArgs -At -c $query)
    if ($LASTEXITCODE -ne 0 -or $persisted.Count -ne 1 -or $persisted[0] -ne 'CONCLUIDA|4|NAO_APROVADO,APROVADO|5') {
        throw 'A persistência divergiu da jornada esperada no navegador.'
    }
    $report.verificacao = @{
        passos = 4
        tentativas = @('NAO_APROVADO', 'APROVADO')
        utilidade = 5
        estado = 'CONCLUIDA'
    }
    $report.status = 'SUCCESS'
} finally {
    foreach ($name in $previousValues.Keys) {
        [Environment]::SetEnvironmentVariable($name, $previousValues[$name], 'Process')
    }
    New-Item -ItemType Directory -Path (Split-Path -Parent $reportPath) -Force | Out-Null
    $report | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath $reportPath -Encoding utf8
    Write-Output "Evidência da homologação: $reportPath"
}
