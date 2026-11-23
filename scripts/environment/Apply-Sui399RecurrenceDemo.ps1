[CmdletBinding()]
param([string]$Python = 'python')

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $root
$environmentFile = Join-Path $root 'backend/.env'
$generator = Join-Path $PSScriptRoot 'generate_sui399_recurrence_demo.py'
if (-not (Test-Path -LiteralPath $environmentFile -PathType Leaf)) {
    throw 'Configure backend/.env antes de aplicar a fixture SUI-399.'
}

$output = Join-Path $env:TEMP ('maestro-sui399-' + [guid]::NewGuid().ToString('N') + '.sql')
$containerPath = '/tmp/maestro-sui399-recurrence-demo.sql'
try {
    & $Python $generator --output $output
    if ($LASTEXITCODE -ne 0) { throw "Geração da fixture SUI-399 falhou (código $LASTEXITCODE)." }

    docker compose --env-file $environmentFile cp $output "postgres:$containerPath"
    if ($LASTEXITCODE -ne 0) { throw 'Não foi possível copiar a fixture SUI-399 para o PostgreSQL.' }

    docker compose --env-file $environmentFile exec -T postgres sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -f /tmp/maestro-sui399-recurrence-demo.sql'
    if ($LASTEXITCODE -ne 0) { throw 'Aplicação da fixture SUI-399 falhou; a transação foi revertida.' }

    Write-Host 'Fixture SUI-399 aplicada e reconciliada pela transação. Seed fixa: 399; empresa: C01; período: novembro/2026.'
} finally {
    if (Test-Path -LiteralPath $output) { Remove-Item -LiteralPath $output -Force }
}
