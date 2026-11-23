[CmdletBinding()]
param([string]$EnvironmentFile = 'backend/.env')

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$resolvedEnvironmentFile = if ([IO.Path]::IsPathRooted($EnvironmentFile)) {
    $EnvironmentFile
} else { Join-Path $repositoryRoot $EnvironmentFile }
$fixture = Join-Path $PSScriptRoot 'sui401-profile-refresh-demo.sql'

if (-not (Test-Path -LiteralPath $resolvedEnvironmentFile -PathType Leaf)) {
    throw "Arquivo de ambiente não encontrado: $resolvedEnvironmentFile"
}
if (-not (Test-Path -LiteralPath $fixture -PathType Leaf)) {
    throw "Fixture SUI-401 não encontrada: $fixture"
}

$config = @{}
foreach ($line in Get-Content -LiteralPath $resolvedEnvironmentFile) {
    if ($line -match '^\s*([^#=\s]+)=(.*)$') { $config[$matches[1]] = $matches[2].Trim() }
}
if ([string]::IsNullOrWhiteSpace($config['DB_USERNAME']) -or
    [string]::IsNullOrWhiteSpace($config['DB_NAME'])) {
    throw 'DB_USERNAME e DB_NAME são obrigatórios no arquivo de ambiente.'
}

Push-Location $repositoryRoot
try {
    $containerPath = '/tmp/sui401-profile-refresh-demo.sql'
    & docker compose --env-file $resolvedEnvironmentFile cp $fixture "postgres:$containerPath"
    if ($LASTEXITCODE -ne 0) { throw 'Não foi possível copiar a fixture SUI-401 para o PostgreSQL.' }

    & docker compose --env-file $resolvedEnvironmentFile exec -T postgres `
        psql -v ON_ERROR_STOP=1 -U $config['DB_USERNAME'] -d $config['DB_NAME'] -f $containerPath
    if ($LASTEXITCODE -ne 0) { throw 'A fixture SUI-401 falhou; a transação foi revertida.' }

    Write-Host 'Fixture SUI-401 aplicada: C01, janela sintética completa agosto–outubro/2026. Reaplicar é seguro.'
} finally {
    Pop-Location
}
