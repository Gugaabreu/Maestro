[CmdletBinding()]
param(
    [string]$EnvironmentFile = 'backend/.env',
    [ValidateRange(30, 900)][int]$TimeoutSeconds = 240,
    [string]$EvidencePath,
    [string]$ReconciliationBaselinePath,
    [string]$FrontendUrl,
    [ValidateSet('MONTHLY', 'BIMONTHLY', 'QUARTERLY', 'SEMESTERLY')][string]$DashboardPeriod = 'MONTHLY',
    [ValidateSet('Required', 'ContractOnly')][string]$ReconciliationMode = 'Required'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$baseSmokeScript = Join-Path $PSScriptRoot 'Test-Sprint2Environment.ps1'
$evidenceValidator = Join-Path $PSScriptRoot 'Test-MvpSmokeEvidence.ps1'
. (Join-Path $PSScriptRoot 'MvpReconciliation.ps1')
$runId = [guid]::NewGuid().ToString('N')
$scenario = 'preparacao'
$resolvedEnvironmentFile = if ([IO.Path]::IsPathRooted($EnvironmentFile)) {
    $EnvironmentFile
} else {
    Join-Path $repositoryRoot $EnvironmentFile
}
$resolvedEvidencePath = if ([string]::IsNullOrWhiteSpace($EvidencePath)) {
    Join-Path $repositoryRoot "artifacts/smoke/mvp-integrated-$runId.json"
} elseif ([IO.Path]::IsPathRooted($EvidencePath)) {
    $EvidencePath
} else {
    Join-Path $repositoryRoot $EvidencePath
}
$resolvedBaselinePath = if ([string]::IsNullOrWhiteSpace($ReconciliationBaselinePath)) {
    $null
} elseif ([IO.Path]::IsPathRooted($ReconciliationBaselinePath)) {
    $ReconciliationBaselinePath
} else {
    Join-Path $repositoryRoot $ReconciliationBaselinePath
}
$externalEnvironment = -not [string]::IsNullOrWhiteSpace($FrontendUrl)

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

function Assert-Metric {
    param(
        [Parameter(Mandatory)]$Metric,
        [Parameter(Mandatory)][string]$Profile,
        [Parameter(Mandatory)][string]$PeriodName,
        [switch]$AllowAbsent
    )

    if ($null -eq $Metric) {
        if ($AllowAbsent) { return }
        throw "Metrica $PeriodName do perfil $Profile esta ausente."
    }
    if ($Metric.status -notin @('CONCLUSIVO', 'INCONCLUSIVO') `
        -or [string]::IsNullOrWhiteSpace($Metric.unidade) -or $null -eq $Metric.cobertura) {
        throw "Metrica $PeriodName do perfil $Profile possui contrato invalido."
    }
    if (($Metric.status -eq 'CONCLUSIVO' -and $null -eq $Metric.valor) `
        -or ($Metric.status -eq 'INCONCLUSIVO' -and $null -ne $Metric.valor)) {
        throw "Metrica $PeriodName do perfil $Profile possui estado e valor inconsistentes."
    }
    if ($Metric.cobertura.total -lt 0 -or $Metric.cobertura.comDadosObrigatorios -lt 0 `
        -or $Metric.cobertura.comDadosObrigatorios -gt $Metric.cobertura.total) {
        throw "Metrica $PeriodName do perfil $Profile possui cobertura invalida."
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
        [Parameter(Mandatory)][string]$Profile,
        [Parameter(Mandatory)][string]$UserAlias,
        [Parameter(Mandatory)][System.Collections.IDictionary]$Filters,
        [switch]$RequireLoadedData,
        [switch]$AllowAbsent,
        [switch]$RequireZeroAndAbsent
    )

    Assert-Status -Response $Response -Expected 200 -Scenario "Dashboard do perfil $Profile"
    $payload = $Response.Content | ConvertFrom-Json
    if ($payload.period -ne $DashboardPeriod -or [string]::IsNullOrWhiteSpace($payload.formulaVersion) `
        -or [string]::IsNullOrWhiteSpace($payload.previousFormulaVersion) `
        -or $null -eq $payload.currentPeriod -or $null -eq $payload.previousPeriod `
        -or $null -eq $payload.metrics) {
        throw "Dashboard do perfil $Profile retornou um contrato incompleto."
    }
    $metricIds = @($payload.metrics | ForEach-Object { $_.metricId } | Sort-Object -Unique)
    $expectedMetricIds = 1..10 | ForEach-Object { 'MET-{0:D2}' -f $_ }
    if ($metricIds.Count -ne @($payload.metrics).Count -or @($metricIds | Where-Object { $_ -notin $expectedMetricIds }).Count -gt 0) {
        throw "Dashboard do perfil $Profile retornou metricas desconhecidas ou duplicadas."
    }
    if (-not $AllowAbsent -and ($metricIds.Count -ne 10 -or (Compare-Object $metricIds $expectedMetricIds))) {
        throw "Dashboard completo do perfil $Profile nao retornou MET-01 a MET-10."
    }
    foreach ($metric in @($payload.metrics)) {
        Assert-Metric -Metric $metric.atual -Profile $Profile -PeriodName 'atual' -AllowAbsent:$AllowAbsent
        Assert-Metric -Metric $metric.anterior -Profile $Profile -PeriodName 'anterior' -AllowAbsent:$AllowAbsent
    }
    if ($RequireLoadedData -and -not (@($payload.metrics | ForEach-Object { $_.atual.cobertura.total }) | Where-Object { $_ -gt 0 })) {
        throw "Dashboard do perfil $Profile nao comprovou dados carregados no periodo atual."
    }

    $obtained = @($expectedMetricIds | ForEach-Object {
        $metricId = $_
        $entry = @($payload.metrics | Where-Object { $_.metricId -eq $metricId })
        $snapshot = if ($entry.Count -eq 1) { $entry[0].atual } else { $null }
        if ($null -eq $snapshot) {
            [ordered]@{ metricId = $metricId; value = $null; unit = $null; status = 'AUSENTE'; coverage = $null }
        } else {
            [ordered]@{
                metricId = $metricId; value = $snapshot.valor; unit = $snapshot.unidade
                status = $snapshot.status; coverage = $snapshot.cobertura
            }
        }
    })
    if ($RequireZeroAndAbsent) {
        if (@($obtained | Where-Object { $_.status -in @('AUSENTE', 'INCONCLUSIVO') -and $null -eq $_.value }).Count -eq 0 `
            -or @($obtained | Where-Object { $_.status -eq 'CONCLUSIVO' -and $_.value -eq 0 }).Count -eq 0) {
            throw "Dashboard incompleto do perfil $Profile deve comprovar ausencia/inconclusividade e um zero conclusivo."
        }
    }

    return [ordered]@{
        status = 'PASSED'
        user = $UserAlias
        profile = $Profile
        period = [ordered]@{
            selected = $payload.period
            from = $payload.currentPeriod.inicioInclusivo
            toExclusive = $payload.currentPeriod.fimExclusivo
        }
        filters = $Filters
        expected = 'MET-01 a MET-10 no escopo autorizado; valores numericos devem ser reconciliados com a S3.8'
        obtained = $obtained
        formulaVersion = $payload.formulaVersion
        reconciliation = if ($ReconciliationMode -eq 'ContractOnly') {
            'NOT_REQUIRED_CONTRACT_ONLY'
        } else {
            'PENDING_SUI_372_AND_S3_8_COMPARISON'
        }
    }
}

function Get-GitValue {
    param([string[]]$Arguments)

    $value = & git -C $repositoryRoot @Arguments
    if ($LASTEXITCODE -ne 0) { return $null }
    return ($value | Select-Object -Last 1).Trim()
}

function ConvertTo-SafeMessage {
    param([Parameter(Mandatory)][string]$Message)

    $sanitized = $Message -replace '(?i)bearer\s+[^\s,;]+', 'Bearer [REDACTED]'
    foreach ($secret in @($tenantAdminPassword, $platformAdminPassword, $managerPassword, $collaboratorPassword)) {
        if (-not [string]::IsNullOrWhiteSpace($secret)) {
            $sanitized = $sanitized.Replace($secret, '[REDACTED]')
        }
    }
    return $sanitized
}

function Write-Evidence {
    param(
        [Parameter(Mandatory)][string]$Status,
        [Parameter(Mandatory)][System.Collections.IDictionary]$Scenarios,
        [string]$FailureMessage,
        [object]$Infrastructure
    )

    $evidence = [ordered]@{
        status = $Status
        runId = $runId
        executedAtUtc = [DateTime]::UtcNow.ToString('o')
        branch = Get-GitValue @('branch', '--show-current')
        revision = Get-GitValue @('rev-parse', 'HEAD')
        environment = if ($externalEnvironment) { 'external-local-e2e' } else { 'docker-compose-local-demo-tenant' }
        dataSource = if ($externalEnvironment) {
            'massa controlada SUI-360 em banco PostgreSQL descartavel'
        } else {
            'tenant de demonstracao carregado no ambiente Docker'
        }
        scenario = $scenario
        scenarios = $Scenarios
    }
    if ($null -ne $Infrastructure) { $evidence.infrastructure = $Infrastructure }
    if ($FailureMessage) { $evidence.failure = ConvertTo-SafeMessage $FailureMessage }

    $evidenceDirectory = Split-Path -Parent $resolvedEvidencePath
    if ($evidenceDirectory) { New-Item -ItemType Directory -Path $evidenceDirectory -Force | Out-Null }
    $evidence | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath $resolvedEvidencePath -Encoding utf8NoBOM
    if ($Status -in @('SUCCESS', 'BLOCKED')) {
        & $evidenceValidator -EvidencePath $resolvedEvidencePath | Out-Null
    }
}

function Invoke-BaseSmoke {
    $hostExecutable = Join-Path $PSHOME 'pwsh.exe'
    if (-not (Test-Path -LiteralPath $hostExecutable -PathType Leaf)) { $hostExecutable = Join-Path $PSHOME 'pwsh' }
    if (-not (Test-Path -LiteralPath $hostExecutable -PathType Leaf)) {
        throw 'Nao foi possivel localizar o executavel PowerShell 7 para executar o smoke base isoladamente.'
    }
    $output = & $hostExecutable -NoProfile -File $baseSmokeScript -EnvironmentFile $resolvedEnvironmentFile -TimeoutSeconds $TimeoutSeconds
    if ($LASTEXITCODE -ne 0) { throw 'O smoke de infraestrutura falhou.' }
    try { return ($output | Out-String | ConvertFrom-Json) } catch { throw 'O smoke de infraestrutura nao gerou evidencia JSON valida.' }
}

# As contas e o segundo tenant pertencem somente ao ambiente de demonstracao.
# Nunca sao lidos de arquivos versionados nem incluídos no artefato de evidencia.
$tenantAdminPassword = $null
$platformAdminPassword = $null
$managerPassword = $null
$collaboratorPassword = $null
$scenarios = [ordered]@{}

try {
    if (-not (Test-Path -LiteralPath $resolvedEnvironmentFile -PathType Leaf)) {
        throw "Arquivo de ambiente nao encontrado: $resolvedEnvironmentFile"
    }
    if (-not $externalEnvironment -and -not (Get-Command docker -ErrorAction SilentlyContinue)) {
        throw 'Docker nao foi encontrado no PATH.'
    }
    if (-not (Test-Path -LiteralPath $baseSmokeScript -PathType Leaf)) {
        throw "Smoke base nao encontrado: $baseSmokeScript"
    }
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
    $otherDepartmentId = Require-EnvironmentValue 'MVP_SMOKE_OTHER_DEPARTMENT_ID'
    $otherEmployeeId = Require-EnvironmentValue 'MVP_SMOKE_OTHER_EMPLOYEE_ID'
    $incompleteCompanyId = Require-EnvironmentValue 'MVP_SMOKE_INCOMPLETE_COMPANY_ID'
    $scenario = 'infraestrutura'
    if ($externalEnvironment) {
        $baseSmoke = [pscustomobject]@{
            backendHealth = 'EXTERNAL'; bffHealth = 'EXTERNAL'; frontendHealth = 'EXTERNAL'
            appliedMigrations = $null; expectedMigrations = $null
        }
        $frontendUrl = $FrontendUrl.TrimEnd('/')
        $scenarios.infrastructure = 'EXTERNAL'
    } else {
        $baseSmoke = Invoke-BaseSmoke
        $scenarios.infrastructure = 'PASSED'
        $frontendPort = Get-PublishedPort -Service 'frontend' -ContainerPort 80
        $frontendUrl = "http://127.0.0.1:$frontendPort"
    }

    $scenario = 'frontend-disponivel'
    $uiResponse = Invoke-Http -Method 'GET' -Uri "$frontendUrl/"
    Assert-Status -Response $uiResponse -Expected 200 -Scenario 'Aplicacao frontend'
    if ($uiResponse.Headers['Content-Type'] -notmatch 'text/html' -or $uiResponse.Content -notmatch '<div\s+id=["'']root["'']') {
        throw 'A pagina inicial do frontend nao possui o documento HTML React esperado.'
    }
    $scenarios.frontendAvailable = 'PASSED'

    $scenario = 'autenticacao'
    $tenantAdminToken = Login -FrontendUrl $frontendUrl -Email $tenantAdminEmail -Password $tenantAdminPassword -Profile 'TENANT_ADMIN'
    $platformAdminToken = Login -FrontendUrl $frontendUrl -Email $platformAdminEmail -Password $platformAdminPassword -Profile 'PLATFORM_ADMIN'
    $managerToken = Login -FrontendUrl $frontendUrl -Email $managerEmail -Password $managerPassword -Profile 'MANAGER'
    $collaboratorToken = Login -FrontendUrl $frontendUrl -Email $collaboratorEmail -Password $collaboratorPassword -Profile 'COLLABORATOR'
    $scenarios.authentication = 'PASSED'

    $scenario = 'dados-controlados'
    $platformAdminDashboard = Invoke-Http -Method 'GET' -Uri "$frontendUrl/api/bff/dashboards/platform-admin?period=$DashboardPeriod&companyId=$([uri]::EscapeDataString($demoCompanyId))" -Headers @{ Authorization = "Bearer $platformAdminToken" }
    $scenarios.platformAdminDemo = Assert-Dashboard -Response $platformAdminDashboard -Profile 'PLATFORM_ADMIN' -UserAlias 'platform-admin' -Filters ([ordered]@{ companyId = $demoCompanyId; period = $DashboardPeriod }) -RequireLoadedData
    $otherCompanyDashboard = Invoke-Http -Method 'GET' -Uri "$frontendUrl/api/bff/dashboards/platform-admin?period=$DashboardPeriod&companyId=$([uri]::EscapeDataString($otherCompanyId))" -Headers @{ Authorization = "Bearer $platformAdminToken" }
    $scenarios.platformAdminOtherTenant = Assert-Dashboard -Response $otherCompanyDashboard -Profile 'PLATFORM_ADMIN' -UserAlias 'platform-admin' -Filters ([ordered]@{ companyId = $otherCompanyId; period = $DashboardPeriod }) -RequireLoadedData
    $otherDepartmentDashboard = Invoke-Http -Method 'GET' -Uri "$frontendUrl/api/bff/dashboards/platform-admin?period=$DashboardPeriod&companyId=$([uri]::EscapeDataString($demoCompanyId))&departmentId=$([uri]::EscapeDataString($otherDepartmentId))" -Headers @{ Authorization = "Bearer $platformAdminToken" }
    $scenarios.platformAdminOtherDepartment = Assert-Dashboard -Response $otherDepartmentDashboard -Profile 'PLATFORM_ADMIN' -UserAlias 'platform-admin' -Filters ([ordered]@{ companyId = $demoCompanyId; departmentId = $otherDepartmentId; period = $DashboardPeriod }) -RequireLoadedData
    $incompleteDashboard = Invoke-Http -Method 'GET' -Uri "$frontendUrl/api/bff/dashboards/platform-admin?period=$DashboardPeriod&companyId=$([uri]::EscapeDataString($incompleteCompanyId))" -Headers @{ Authorization = "Bearer $platformAdminToken" }
    $scenarios.incompleteDataDashboard = Assert-Dashboard -Response $incompleteDashboard -Profile 'PLATFORM_ADMIN' -UserAlias 'platform-admin' -Filters ([ordered]@{ companyId = $incompleteCompanyId; period = $DashboardPeriod }) -AllowAbsent -RequireZeroAndAbsent
    $scenarios.controlledData = 'PASSED'

    $scenario = 'dashboards-autorizados'
    $tenantAdminDashboard = Invoke-Http -Method 'GET' -Uri "$frontendUrl/api/bff/dashboards/company-admin?period=$DashboardPeriod" -Headers @{ Authorization = "Bearer $tenantAdminToken" }
    $scenarios.tenantAdminDashboard = Assert-Dashboard -Response $tenantAdminDashboard -Profile 'TENANT_ADMIN' -UserAlias 'tenant-admin' -Filters ([ordered]@{ period = $DashboardPeriod }) -RequireLoadedData
    $managerDashboard = Invoke-Http -Method 'GET' -Uri "$frontendUrl/api/bff/dashboards/manager?period=$DashboardPeriod" -Headers @{ Authorization = "Bearer $managerToken" }
    $scenarios.managerDashboard = Assert-Dashboard -Response $managerDashboard -Profile 'MANAGER' -UserAlias 'manager' -Filters ([ordered]@{ period = $DashboardPeriod }) -RequireLoadedData

    $collaboratorDashboard = Invoke-Http -Method 'GET' -Uri "$frontendUrl/api/bff/dashboards/collaborator?period=$DashboardPeriod" -Headers @{ Authorization = "Bearer $collaboratorToken" }
    $scenarios.collaboratorDashboard = Assert-Dashboard -Response $collaboratorDashboard -Profile 'COLLABORATOR' -UserAlias 'collaborator' -Filters ([ordered]@{ period = $DashboardPeriod }) -RequireLoadedData
    $scenarios.authorizedDashboards = 'PASSED'

    $scenario = 'isolamento-multiempresa'
    $crossTenant = Invoke-Http -Method 'GET' -Uri "$frontendUrl/api/v1/empresas/$([uri]::EscapeDataString($otherCompanyId))/metricas" -Headers @{ Authorization = "Bearer $tenantAdminToken" }
    Assert-Status -Response $crossTenant -Expected 403 -Scenario 'Consulta cross-tenant'
    if ($crossTenant.Content -match 'MET-0[1-9]|MET-10') {
        throw 'A resposta negada cross-tenant contem indicadores e pode expor dados.'
    }
    $scenarios.crossTenantDenied = [ordered]@{
        status = 'PASSED'; user = 'tenant-admin'; profile = 'TENANT_ADMIN'
        filters = [ordered]@{ companyId = $otherCompanyId }
        expected = 403; obtained = [int]$crossTenant.StatusCode
    }

    $scenario = 'isolamento-departamento'
    $crossDepartment = Invoke-Http -Method 'GET' -Uri "$frontendUrl/api/bff/dashboards/manager?period=$DashboardPeriod&departmentId=$([uri]::EscapeDataString($otherDepartmentId))" -Headers @{ Authorization = "Bearer $managerToken" }
    Assert-Status -Response $crossDepartment -Expected 403 -Scenario 'Consulta do gestor fora do departamento'
    if ($crossDepartment.Content -match 'MET-0[1-9]|MET-10') {
        throw 'A resposta negada cross-department contem indicadores e pode expor dados.'
    }
    $scenarios.crossDepartmentDenied = [ordered]@{
        status = 'PASSED'; user = 'manager'; profile = 'MANAGER'
        filters = [ordered]@{ departmentId = $otherDepartmentId; period = $DashboardPeriod }
        expected = 403; obtained = [int]$crossDepartment.StatusCode
    }

    $scenario = 'isolamento-colaborador'
    $crossUser = Invoke-Http -Method 'GET' -Uri "$frontendUrl/api/v1/empresas/$([uri]::EscapeDataString($demoCompanyId))/metricas?funcionarioId=$([uri]::EscapeDataString($otherEmployeeId))" -Headers @{ Authorization = "Bearer $collaboratorToken" }
    Assert-Status -Response $crossUser -Expected 403 -Scenario 'Consulta do colaborador sobre outro funcionario'
    if ($crossUser.Content -match 'MET-0[1-9]|MET-10') {
        throw 'A resposta negada cross-user contem indicadores e pode expor dados.'
    }
    $scenarios.crossUserDenied = [ordered]@{
        status = 'PASSED'; user = 'collaborator'; profile = 'COLLABORATOR'
        filters = [ordered]@{ employeeId = $otherEmployeeId; period = $DashboardPeriod }
        expected = 403; obtained = [int]$crossUser.StatusCode
    }

    $scenario = 'evidencia'
    $infrastructure = [ordered]@{
        backendHealth = $baseSmoke.backendHealth
        bffHealth = $baseSmoke.bffHealth
        frontendHealth = $baseSmoke.frontendHealth
        appliedMigrations = $baseSmoke.appliedMigrations
        expectedMigrations = $baseSmoke.expectedMigrations
    }
    if ($ReconciliationMode -eq 'Required' -and [string]::IsNullOrWhiteSpace($resolvedBaselinePath)) {
        Write-Evidence -Status 'BLOCKED' -Scenarios $scenarios -Infrastructure $infrastructure
        Get-Content -LiteralPath $resolvedEvidencePath -Raw
        Write-Warning 'Homologacao bloqueada: informe -ReconciliationBaselinePath com o baseline sanitizado da S3.8.'
        exit 2
    }
    if ($ReconciliationMode -eq 'Required') {
        Invoke-MvpReconciliationBaseline -BaselinePath $resolvedBaselinePath -Scenarios $scenarios
    }
    Write-Evidence -Status 'SUCCESS' -Scenarios $scenarios -Infrastructure $infrastructure
    Get-Content -LiteralPath $resolvedEvidencePath -Raw
} catch {
    $scenarios[$scenario] = 'FAILED'
    try { Write-Evidence -Status 'FAILED' -Scenarios $scenarios -FailureMessage $_.Exception.Message } catch { Write-Warning 'Nao foi possivel gravar a evidencia de falha.' }
    Write-Warning 'Estado atual dos servicos:'
    if (-not $externalEnvironment) {
        try { Invoke-Compose -CommandArguments @('ps') } catch { Write-Warning $_.Exception.Message }
    }
    Write-Error "Smoke test integrado do MVP falhou no cenario '$scenario'. $($_.Exception.Message)"
    Write-Host "Evidencia sanitizada: $resolvedEvidencePath"
    exit 1
}
