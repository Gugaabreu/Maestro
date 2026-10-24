[CmdletBinding()]
param(
    [string]$EnvironmentFile = 'backend/.env',
    [string]$DatabaseName,
    [string]$PsqlPath
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$resolvedEnvironmentFile = if ([IO.Path]::IsPathRooted($EnvironmentFile)) {
    $EnvironmentFile
} else { Join-Path $repositoryRoot $EnvironmentFile }
$fixture = Join-Path $PSScriptRoot 'mvp-metrics-e2e-fixture.sql'

if (-not (Test-Path -LiteralPath $resolvedEnvironmentFile -PathType Leaf)) {
    throw "Arquivo de ambiente não encontrado: $resolvedEnvironmentFile"
}
if (-not (Test-Path -LiteralPath $fixture -PathType Leaf)) {
    throw "Fixture SQL não encontrada: $fixture"
}

$config = @{}
foreach ($line in Get-Content -LiteralPath $resolvedEnvironmentFile) {
    if ($line -match '^\s*([^#=\s]+)=(.*)$') { $config[$matches[1]] = $matches[2].Trim() }
}
$databaseUser = $config['DB_USERNAME']
$databaseName = if ([string]::IsNullOrWhiteSpace($DatabaseName)) { $config['DB_NAME'] } else { $DatabaseName }
if ([string]::IsNullOrWhiteSpace($databaseUser) -or [string]::IsNullOrWhiteSpace($databaseName)) {
    throw 'DB_USERNAME e DB_NAME são obrigatórios para preparar a fixture.'
}

if (-not [string]::IsNullOrWhiteSpace($PsqlPath)) {
    if (-not (Test-Path -LiteralPath $PsqlPath -PathType Leaf)) {
        throw "psql não encontrado: $PsqlPath"
    }
    $previousPassword = [Environment]::GetEnvironmentVariable('PGPASSWORD', 'Process')
    try {
        [Environment]::SetEnvironmentVariable('PGPASSWORD', $config['DB_PASSWORD'], 'Process')
        $databaseHost = if ($config['DB_HOST']) { $config['DB_HOST'] } else { 'localhost' }
        $databasePort = if ($config['DB_PORT']) { $config['DB_PORT'] } else { '5432' }
        & $PsqlPath -v ON_ERROR_STOP=1 -h $databaseHost -p $databasePort -U $databaseUser -d $databaseName -f $fixture
        if ($LASTEXITCODE -ne 0) { throw 'A preparação da massa E2E no PostgreSQL local falhou.' }
    } finally {
        [Environment]::SetEnvironmentVariable('PGPASSWORD', $previousPassword, 'Process')
    }
} else {
    $containerPath = '/tmp/mvp-metrics-e2e-fixture.sql'
    & docker compose --env-file $resolvedEnvironmentFile cp $fixture "postgres:$containerPath"
    if ($LASTEXITCODE -ne 0) { throw 'Não foi possível copiar a fixture para o PostgreSQL.' }
    & docker compose --env-file $resolvedEnvironmentFile exec -T postgres `
        psql -v ON_ERROR_STOP=1 -U $databaseUser -d $databaseName -f $containerPath
    if ($LASTEXITCODE -ne 0) { throw 'A preparação da massa E2E falhou.' }
}

[pscustomobject]@{
    status = 'READY'
    demoCompanyId = 'E2E-DEMO'
    incompleteCompanyId = 'E2E-INCOMPLETE'
    otherCompanyId = 'E2E-OTHER'
    managerDepartmentId = 'E2E-DEMO-MANAGED'
    otherDepartmentId = 'E2E-DEMO-OTHER'
    otherEmployeeId = 'E2E-OTHER-EMPLOYEE'
    tenantAdminEmail = 'tenant-admin.e2e@qsoft.local'
    managerEmail = 'manager.e2e@qsoft.local'
    collaboratorEmail = 'collaborator.e2e@qsoft.local'
}
