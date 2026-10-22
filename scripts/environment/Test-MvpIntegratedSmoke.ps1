[CmdletBinding()]
param(
    [string]$EnvironmentFile = 'backend/.env',
    [ValidateRange(30, 900)][int]$TimeoutSeconds = 240,
    [string]$EvidencePath
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$baseSmokeScript = Join-Path $PSScriptRoot 'Test-Sprint2Environment.ps1'
$resolvedEnvironmentFile = if ([IO.Path]::IsPathRooted($EnvironmentFile)) {
    $EnvironmentFile
} else {
    Join-Path $repositoryRoot $EnvironmentFile
}

function Require-EnvironmentValue {
    param([Parameter(Mandatory)][string]$Name)

    $value = [Environment]::GetEnvironmentVariable($Name)
    if ([string]::IsNullOrWhiteSpace($value)) {
        throw "Defina a variavel de ambiente $Name antes de executar o smoke autenticado."
    }
    return $value.Trim()
}

function Invoke-Compose {
    param(
        [Parameter(Mandatory)][string[]]$CommandArguments,
        [switch]$CaptureOutput
    )

    $output = & docker compose --env-file $resolvedEnvironmentFile @CommandArguments
    if ($LASTEXITCODE -ne 0) {
        throw "docker compose falhou com codigo $LASTEXITCODE."
    }
    if ($CaptureOutput) { return @($output) }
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
        throw "Nao foi possivel identificar a porta publicada de $Service a partir de '$binding'."
    }
    return [int]$match.Groups[1].Value
}

function Invoke-Http {
    param(
        [Parameter(Mandatory)][string]$Method,
        [Parameter(Mandatory)][string]$Uri,
        [hashtable]$Headers = @{},
        [object]$Body
    )

    $parameters = @{
        Method = $Method
        Uri = $Uri
        Headers = $Headers
        TimeoutSec = 20
        SkipHttpErrorCheck = $true
        UseBasicParsing = $true
    }
    if ($null -ne $Body) {
        $parameters['ContentType'] = 'application/json'
        $parameters['Body'] = ($Body | ConvertTo-Json -Compress)
    }
    return Invoke-WebRequest @parameters
}

function Assert-Status {
    param(
        [Parameter(Mandatory)]$Response,
        [Parameter(Mandatory)][int]$Expected,
        [Parameter(Mandatory)][string]$Scenario
    )

    if ([int]$Response.StatusCode -ne $Expected) {
        throw "$Scenario retornou HTTP $($Response.StatusCode); era esperado HTTP $Expected."
    }
}

function Login {
    param(
        [Parameter(Mandatory)][string]$FrontendUrl,
        [Parameter(Mandatory)][string]$Email,
        [Parameter(Mandatory)][string]$Password,
        [Parameter(Mandatory)][string]$Profile
    )

    $response = Invoke-Http -Method 'POST' -Uri "$FrontendUrl/api/login" -Body @{
        email = $Email
        password = $Password
    }
    Assert-Status -Response $response -Expected 200 -Scenario "Login do perfil $Profile"
    $payload = $response.Content | ConvertFrom-Json
    if ([string]::IsNullOrWhiteSpace($payload.accessToken) -or $payload.tokenType -ne 'Bearer') {
        throw "Login do perfil $Profile nao retornou uma sessao Bearer valida."
    }
    return $payload.accessToken
}

function Assert-Dashboard {
    param(
        [Parameter(Mandatory)]$Response,
        [Parameter(Mandatory)][string]$Profile
    )

    Assert-Status -Response $Response -Expected 200 -Scenario "Dashboard do perfil $Profile"
    $payload = $Response.Content | ConvertFrom-Json
    if ($payload.period -ne 'BIMONTHLY' -or [string]::IsNullOrWhiteSpace($payload.formulaVersion) `
        -or $null -eq $payload.currentPeriod -or $null -eq $payload.previousPeriod `
        -or (@($payload.metrics)).Count -ne 10) {
        throw "Dashboard do perfil $Profile retornou um contrato incompleto."
    }
    $metricIds = @($payload.metrics | ForEach-Object { $_.metricId } | Sort-Object -Unique)
    if ($metricIds.Count -ne 10 -or $metricIds -notcontains 'MET-01' -or $metricIds -notcontains 'MET-10') {
        throw "Dashboard do perfil $Profile nao retornou MET-01 a MET-10."
    }
}

function Get-GitValue {
    param([string[]]$Arguments)

    $value = & git -C $repositoryRoot @Arguments
    if ($LASTEXITCODE -ne 0) { return $null }
    return ($value | Select-Object -Last 1).Trim()
}

if (-not (Test-Path -LiteralPath $resolvedEnvironmentFile -PathType Leaf)) {
    throw "Arquivo de ambiente nao encontrado: $resolvedEnvironmentFile"
}
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    throw 'Docker nao foi encontrado no PATH.'
}
if (-not (Test-Path -LiteralPath $baseSmokeScript -PathType Leaf)) {
    throw "Smoke base nao encontrado: $baseSmokeScript"
}

# As contas e o segundo tenant pertencem somente ao ambiente de demonstracao.
# Nunca sao lidos de arquivos versionados nem incluídos no artefato de evidencia.
$tenantAdminEmail = Require-EnvironmentValue 'MVP_SMOKE_TENANT_ADMIN_EMAIL'
$tenantAdminPassword = Require-EnvironmentValue 'MVP_SMOKE_TENANT_ADMIN_PASSWORD'
$platformAdminEmail = Require-EnvironmentValue 'MVP_SMOKE_PLATFORM_ADMIN_EMAIL'
$platformAdminPassword = Require-EnvironmentValue 'MVP_SMOKE_PLATFORM_ADMIN_PASSWORD'
$managerEmail = Require-EnvironmentValue 'MVP_SMOKE_MANAGER_EMAIL'
$managerPassword = Require-EnvironmentValue 'MVP_SMOKE_MANAGER_PASSWORD'
$collaboratorEmail = Require-EnvironmentValue 'MVP_SMOKE_COLLABORATOR_EMAIL'
$collaboratorPassword = Require-EnvironmentValue 'MVP_SMOKE_COLLABORATOR_PASSWORD'
$demoCompanyId = Require-EnvironmentValue 'MVP_SMOKE_DEMO_COMPANY_ID'
$otherCompanyId = Require-EnvironmentValue 'MVP_SMOKE_OTHER_COMPANY_ID'

try {
    $baseSmokeArguments = @('-EnvironmentFile', $resolvedEnvironmentFile, '-TimeoutSeconds', $TimeoutSeconds)
    $baseSmokeOutput = & $baseSmokeScript @baseSmokeArguments
    if ($LASTEXITCODE -ne 0) { throw 'O smoke de infraestrutura falhou.' }
    $baseSmoke = ($baseSmokeOutput | Out-String | ConvertFrom-Json)

    $frontendPort = Get-PublishedPort -Service 'frontend' -ContainerPort 80
    $frontendUrl = "http://127.0.0.1:$frontendPort"

    $uiResponse = Invoke-Http -Method 'GET' -Uri "$frontendUrl/"
    Assert-Status -Response $uiResponse -Expected 200 -Scenario 'Aplicacao frontend'
    if ($uiResponse.Content -notmatch '<div id="root">') {
        throw 'A pagina inicial do frontend nao contem o elemento raiz esperado.'
    }

    $tenantAdminToken = Login -FrontendUrl $frontendUrl -Email $tenantAdminEmail -Password $tenantAdminPassword -Profile 'TENANT_ADMIN'
    $platformAdminToken = Login -FrontendUrl $frontendUrl -Email $platformAdminEmail -Password $platformAdminPassword -Profile 'PLATFORM_ADMIN'
    $managerToken = Login -FrontendUrl $frontendUrl -Email $managerEmail -Password $managerPassword -Profile 'MANAGER'
    $collaboratorToken = Login -FrontendUrl $frontendUrl -Email $collaboratorEmail -Password $collaboratorPassword -Profile 'COLLABORATOR'

    $tenantAdminDashboard = Invoke-Http -Method 'GET' -Uri "$frontendUrl/api/bff/dashboards/company-admin?period=BIMONTHLY" -Headers @{ Authorization = "Bearer $tenantAdminToken" }
    Assert-Dashboard -Response $tenantAdminDashboard -Profile 'TENANT_ADMIN'

    $platformAdminDashboard = Invoke-Http -Method 'GET' -Uri "$frontendUrl/api/bff/dashboards/platform-admin?period=BIMONTHLY&companyId=$([uri]::EscapeDataString($demoCompanyId))" -Headers @{ Authorization = "Bearer $platformAdminToken" }
    Assert-Dashboard -Response $platformAdminDashboard -Profile 'PLATFORM_ADMIN'

    $managerDashboard = Invoke-Http -Method 'GET' -Uri "$frontendUrl/api/bff/dashboards/manager?period=BIMONTHLY" -Headers @{ Authorization = "Bearer $managerToken" }
    Assert-Dashboard -Response $managerDashboard -Profile 'MANAGER'

    $collaboratorDashboard = Invoke-Http -Method 'GET' -Uri "$frontendUrl/api/bff/dashboards/collaborator?period=BIMONTHLY" -Headers @{ Authorization = "Bearer $collaboratorToken" }
    Assert-Dashboard -Response $collaboratorDashboard -Profile 'COLLABORATOR'

    $crossTenant = Invoke-Http -Method 'GET' -Uri "$frontendUrl/api/v1/empresas/$([uri]::EscapeDataString($otherCompanyId))/metricas" -Headers @{ Authorization = "Bearer $tenantAdminToken" }
    Assert-Status -Response $crossTenant -Expected 403 -Scenario 'Consulta cross-tenant'
    if ($crossTenant.Content -match 'MET-0[1-9]|MET-10') {
        throw 'A resposta negada cross-tenant contem indicadores e pode expor dados.'
    }

    $result = [ordered]@{
        status = 'SUCCESS'
        executedAtUtc = [DateTime]::UtcNow.ToString('o')
        branch = Get-GitValue @('branch', '--show-current')
        revision = Get-GitValue @('rev-parse', 'HEAD')
        environment = 'docker-compose-local-demo-tenant'
        dataSource = 'tenant de demonstracao previamente carregado pela SUI-372'
        infrastructure = [ordered]@{
            backendHealth = $baseSmoke.backendHealth
            bffHealth = $baseSmoke.bffHealth
            frontendHealth = $baseSmoke.frontendHealth
            appliedMigrations = $baseSmoke.appliedMigrations
            expectedMigrations = $baseSmoke.expectedMigrations
        }
        scenarios = [ordered]@{
            frontendAvailable = 'PASSED'
            tenantAdminDashboard = 'PASSED'
            platformAdminDashboard = 'PASSED'
            managerDashboard = 'PASSED'
            collaboratorDashboard = 'PASSED'
            crossTenantDenied = 'PASSED'
        }
    }

    $json = $result | ConvertTo-Json -Depth 6
    if ($EvidencePath) {
        $resolvedEvidencePath = if ([IO.Path]::IsPathRooted($EvidencePath)) { $EvidencePath } else { Join-Path $repositoryRoot $EvidencePath }
        $evidenceDirectory = Split-Path -Parent $resolvedEvidencePath
        if ($evidenceDirectory) { New-Item -ItemType Directory -Path $evidenceDirectory -Force | Out-Null }
        Set-Content -LiteralPath $resolvedEvidencePath -Value $json -Encoding utf8NoBOM
    }
    $json
} catch {
    Write-Warning 'Estado atual dos servicos:'
    try { Invoke-Compose -CommandArguments @('ps') } catch { Write-Warning $_.Exception.Message }
    Write-Error "Smoke test integrado do MVP falhou. $($_.Exception.Message)"
    exit 1
}
