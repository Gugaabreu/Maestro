[CmdletBinding()]
param(
    [uri]$HomologationBaseUrl,
    [uri]$HttpBaseUrl,
    [switch]$IncludePostgreSql,
    [switch]$RequireTls,
    [string]$OutputPath
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$backendDirectory = Join-Path $repositoryRoot 'backend'

if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    throw 'Maven não foi encontrado no PATH.'
}

$securityTests = @(
    'SegurancaTecnicaMvpTests',
    'CadastroUsuarioRbacBddTests',
    'RbacMultiTenantEndpointTests',
    'TraceIdLoggingIntegrationTests',
    'StructuredLoggingOutputTests',
    'MetadadoUsoIaPersistenceTests',
    'AlertasFinOpsEndpointTests',
    'ImportacaoEndpointTests'
) -join ','

Push-Location $backendDirectory
try {
    & mvn "-Dtest=$securityTests" test
    if ($LASTEXITCODE -ne 0) {
        throw "A suíte técnica de segurança falhou com código $LASTEXITCODE."
    }

    $postgresStatus = 'SKIPPED'
    if ($IncludePostgreSql) {
        & mvn '-Ppostgres-integration' verify
        if ($LASTEXITCODE -ne 0) {
            throw "A integração de segurança com PostgreSQL falhou com código $LASTEXITCODE."
        }
        $postgresStatus = 'PASSED'
    }
} finally {
    Pop-Location
}

$tls = if ($null -eq $HomologationBaseUrl) {
    [ordered]@{
        status = 'PENDING'
        reason = 'Ambiente de homologação ainda não publicado.'
    }
} else {
    $arguments = @{ BaseUrl = $HomologationBaseUrl }
    if ($null -ne $HttpBaseUrl) {
        $arguments.HttpBaseUrl = $HttpBaseUrl
    }
    $output = & (Join-Path $PSScriptRoot 'Test-HomologationTls.ps1') @arguments
    $output | ConvertFrom-Json
}

$overallStatus = if ($tls.status -eq 'SUCCESS') { 'SUCCESS' } else { 'PENDING' }
$result = [ordered]@{
    status = $overallStatus
    checkedAt = [DateTimeOffset]::UtcNow.ToString('o')
    automatedSecurityTests = 'PASSED'
    postgreSqlIntegration = $postgresStatus
    tlsValidation = $tls
}
$json = $result | ConvertTo-Json -Depth 6

if (-not [string]::IsNullOrWhiteSpace($OutputPath)) {
    $resolvedOutput = if ([IO.Path]::IsPathRooted($OutputPath)) {
        $OutputPath
    } else {
        Join-Path $repositoryRoot $OutputPath
    }
    $outputDirectory = Split-Path -Parent $resolvedOutput
    if (-not [string]::IsNullOrWhiteSpace($outputDirectory)) {
        [IO.Directory]::CreateDirectory($outputDirectory) | Out-Null
    }
    [IO.File]::WriteAllText($resolvedOutput, $json, [Text.UTF8Encoding]::new($false))
}

$json
if ($RequireTls -and $overallStatus -ne 'SUCCESS') {
    Write-Error 'A validação TLS é obrigatória, mas permanece pendente.'
    exit 2
}
