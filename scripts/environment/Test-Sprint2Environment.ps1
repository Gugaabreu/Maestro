[CmdletBinding()]
param(
    [string]$EnvironmentFile = 'backend/.env',
    [ValidateRange(30, 900)][int]$TimeoutSeconds = 240,
    [switch]$ResetData
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$resolvedEnvironmentFile = if ([IO.Path]::IsPathRooted($EnvironmentFile)) {
    $EnvironmentFile
} else {
    Join-Path $repositoryRoot $EnvironmentFile
}

if (-not (Test-Path -LiteralPath $resolvedEnvironmentFile -PathType Leaf)) {
    throw "Arquivo de ambiente não encontrado: $resolvedEnvironmentFile"
}
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    throw 'Docker não foi encontrado no PATH.'
}

function Invoke-Compose {
    param(
        [Parameter(Mandatory)][string[]]$CommandArguments,
        [switch]$CaptureOutput
    )

    $output = & docker compose --env-file $resolvedEnvironmentFile @CommandArguments
    if ($LASTEXITCODE -ne 0) {
        throw "docker compose falhou com código $LASTEXITCODE."
    }
    if ($CaptureOutput) {
        return @($output)
    }
    $output | Out-Host
}

function Get-PublishedPort {
    param(
        [Parameter(Mandatory)][string]$Service,
        [Parameter(Mandatory)][int]$ContainerPort
    )

    $binding = (Invoke-Compose -CaptureOutput -CommandArguments @('port', $Service, [string]$ContainerPort) |
        Select-Object -Last 1).Trim()
    $match = [regex]::Match($binding, ':(\d+)$')
    if (-not $match.Success) {
        throw "Não foi possível identificar a porta publicada de $Service a partir de '$binding'."
    }
    return [int]$match.Groups[1].Value
}

function Get-HttpStatusCode {
    param([Parameter(Mandatory)][string]$Uri)

    try {
        $response = Invoke-WebRequest -UseBasicParsing -Uri $Uri -TimeoutSec 5
        return [int]$response.StatusCode
    } catch {
        $errorResponse = $_.Exception.Response
        if ($null -ne $errorResponse -and $null -ne $errorResponse.StatusCode) {
            return [int]$errorResponse.StatusCode
        }
        throw
    }
}

try {
    Invoke-Compose -CommandArguments @('config', '--quiet')
    if ($ResetData) {
        Invoke-Compose -CommandArguments @('down', '--volumes', '--remove-orphans')
    }
    Invoke-Compose -CommandArguments @('up', '--build', '--detach')

    $backendPort = Get-PublishedPort -Service 'backend' -ContainerPort 8080
    $bffPort = Get-PublishedPort -Service 'bff' -ContainerPort 3000
    $frontendPort = Get-PublishedPort -Service 'frontend' -ContainerPort 80
    $backendUrl = "http://127.0.0.1:$backendPort/actuator/health"
    $bffUrl = "http://127.0.0.1:$bffPort/health"
    $frontendUrl = "http://127.0.0.1:$frontendPort/health"
    $deadline = [DateTime]::UtcNow.AddSeconds($TimeoutSeconds)
    $backendHealthy = $false
    $bffHealthy = $false
    $frontendHealthy = $false

    do {
        try {
            $backendHealth = Invoke-RestMethod -Uri $backendUrl -TimeoutSec 5
            $backendHealthy = $backendHealth.status -eq 'UP'
        } catch {
            $backendHealthy = $false
        }

        try {
            $bffHealth = Invoke-RestMethod -Uri $bffUrl -TimeoutSec 5
            $bffHealthy = $bffHealth.status -eq 'UP'
        } catch {
            $bffHealthy = $false
        }

        try {
            $frontendHealth = Invoke-WebRequest -UseBasicParsing -Uri $frontendUrl -TimeoutSec 5
            $frontendHealthy = $frontendHealth.StatusCode -eq 200
        } catch {
            $frontendHealthy = $false
        }

        if (-not ($backendHealthy -and $bffHealthy -and $frontendHealthy)) {
            Start-Sleep -Seconds 2
        }
    } while ([DateTime]::UtcNow -lt $deadline -and -not ($backendHealthy -and $bffHealthy -and $frontendHealthy))

    if (-not ($backendHealthy -and $bffHealthy -and $frontendHealthy)) {
        throw "Os health checks não ficaram disponíveis em até $TimeoutSeconds segundos."
    }

    $apiProxyStatus = Get-HttpStatusCode -Uri "http://127.0.0.1:$frontendPort/api/v1/consumos-ia"
    if ($apiProxyStatus -ne 401) {
        throw "O proxy /api do frontend retornou HTTP $apiProxyStatus; era esperado HTTP 401 do backend."
    }

    $bffProxyStatus = Get-HttpStatusCode -Uri "http://127.0.0.1:$frontendPort/api/bff/dashboards/collaborator"
    if ($bffProxyStatus -ne 401) {
        throw "O proxy /api/bff do frontend retornou HTTP $bffProxyStatus; era esperado HTTP 401 do BFF."
    }

    $runningServices = @(Invoke-Compose -CaptureOutput -CommandArguments @('ps', '--services', '--status', 'running'))
    foreach ($service in @('postgres', 'backend', 'bff', 'frontend')) {
        if ($service -notin $runningServices) {
            throw "O serviço '$service' não está em execução."
        }
    }

    $migrationCommand = 'PGPASSWORD="$POSTGRES_PASSWORD" psql -h 127.0.0.1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -tAc "SELECT COUNT(*) FROM flyway_schema_history WHERE success = true;"'
    $migrationOutput = Invoke-Compose -CaptureOutput -CommandArguments @(
        'exec', '-T', 'postgres', 'sh', '-ec', $migrationCommand
    )
    $appliedMigrations = [int](($migrationOutput -join '').Trim())
    $sqlMigrations = @(Get-ChildItem `
        -LiteralPath (Join-Path $repositoryRoot 'backend/src/main/resources/db/migration') `
        -Filter 'V*__*.sql')
    $javaMigrations = @(Get-ChildItem `
        -LiteralPath (Join-Path $repositoryRoot 'backend/src/main/java/db/migration') `
        -Filter 'V*__*.java')
    $expectedMigrations = $sqlMigrations.Count + $javaMigrations.Count
    if ($appliedMigrations -ne $expectedMigrations) {
        throw "Flyway aplicou $appliedMigrations de $expectedMigrations migrations versionadas."
    }

    [ordered]@{
        status = 'SUCCESS'
        services = @('postgres', 'backend', 'bff', 'frontend')
        backendHealth = $backendHealth.status
        bffHealth = $bffHealth.status
        frontendHealth = 'UP'
        apiProxyStatus = $apiProxyStatus
        bffProxyStatus = $bffProxyStatus
        appliedMigrations = $appliedMigrations
        expectedMigrations = $expectedMigrations
    } | ConvertTo-Json
} catch {
    Write-Warning 'Estado atual dos serviços:'
    & docker compose --env-file $resolvedEnvironmentFile ps
    Write-Warning 'Últimas linhas dos logs:'
    & docker compose --env-file $resolvedEnvironmentFile logs --tail 80 postgres backend bff frontend
    Write-Error "Smoke test da Sprint 2 falhou. $($_.Exception.Message)"
    exit 1
}
