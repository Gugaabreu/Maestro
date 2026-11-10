[CmdletBinding()]
param(
    [string]$EnvironmentFile = 'backend/.env',
    [string]$PsqlPath
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$resolvedEnvironmentFile = if ([IO.Path]::IsPathRooted($EnvironmentFile)) {
    $EnvironmentFile
} else { Join-Path $repositoryRoot $EnvironmentFile }
$fixture = Join-Path $PSScriptRoot 'manager-dashboard-demo.sql'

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
$databaseName = $config['DB_NAME']
if ([string]::IsNullOrWhiteSpace($databaseUser) -or [string]::IsNullOrWhiteSpace($databaseName)) {
    throw 'DB_USERNAME e DB_NAME são obrigatórios para aplicar a fixture.'
}

Push-Location $repositoryRoot
try {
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
            if ($LASTEXITCODE -ne 0) { throw 'Não foi possível aplicar a fixture do dashboard do gestor.' }
        } finally {
            [Environment]::SetEnvironmentVariable('PGPASSWORD', $previousPassword, 'Process')
        }
    } else {
        $containerPath = '/tmp/manager-dashboard-demo.sql'
        & docker compose --env-file $resolvedEnvironmentFile cp $fixture "postgres:$containerPath"
        if ($LASTEXITCODE -ne 0) { throw 'Não foi possível copiar a fixture para o PostgreSQL.' }
        & docker compose --env-file $resolvedEnvironmentFile exec -T postgres `
            psql -v ON_ERROR_STOP=1 -U $databaseUser -d $databaseName -f $containerPath
        if ($LASTEXITCODE -ne 0) { throw 'Não foi possível aplicar a fixture do dashboard do gestor.' }
    }
} finally {
    Pop-Location
}
