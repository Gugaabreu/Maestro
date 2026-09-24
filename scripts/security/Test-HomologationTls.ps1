[CmdletBinding()]
param(
    [Parameter(Mandatory)][uri]$BaseUrl,
    [uri]$HttpBaseUrl,
    [ValidateRange(5, 60)][int]$TimeoutSeconds = 15
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

if ($BaseUrl.Scheme -ne 'https') {
    throw "A URL de homologação deve usar HTTPS: $BaseUrl"
}

function Join-EndpointUri {
    param([Parameter(Mandatory)][uri]$Root, [Parameter(Mandatory)][string]$Path)
    return [uri]::new($Root, $Path)
}

function Invoke-TlsHandshake {
    param(
        [Parameter(Mandatory)][Security.Authentication.SslProtocols]$Protocol,
        [Parameter(Mandatory)][bool]$ValidateCertificate
    )

    $port = if ($BaseUrl.IsDefaultPort) { 443 } else { $BaseUrl.Port }
    $tcp = [Net.Sockets.TcpClient]::new()
    $ssl = $null
    $timeout = [Threading.CancellationTokenSource]::new([TimeSpan]::FromSeconds($TimeoutSeconds))
    try {
        $tcp.ConnectAsync($BaseUrl.DnsSafeHost, $port, $timeout.Token).GetAwaiter().GetResult()
        $validationCallback = if ($ValidateCertificate) {
            $null
        } else {
            { param($sender, $certificate, $chain, $errors) return $true }
        }
        $ssl = [Net.Security.SslStream]::new($tcp.GetStream(), $false, $validationCallback)
        $options = [Net.Security.SslClientAuthenticationOptions]::new()
        $options.TargetHost = $BaseUrl.DnsSafeHost
        $options.EnabledSslProtocols = $Protocol
        $options.CertificateRevocationCheckMode = [Security.Cryptography.X509Certificates.X509RevocationMode]::Online
        $ssl.AuthenticateAsClientAsync($options, $timeout.Token).GetAwaiter().GetResult()
        return [ordered]@{
            accepted = $true
            negotiatedProtocol = [string]$ssl.SslProtocol
            cipher = [string]$ssl.NegotiatedCipherSuite
            certificate = if ($null -eq $ssl.RemoteCertificate) {
                $null
            } else {
                [Security.Cryptography.X509Certificates.X509Certificate2]::new($ssl.RemoteCertificate)
            }
        }
    } catch {
        return [ordered]@{
            accepted = $false
            errorType = $_.Exception.GetType().Name
        }
    } finally {
        $timeout.Dispose()
        if ($null -ne $ssl) {
            $ssl.Dispose()
        }
        $tcp.Dispose()
    }
}

function Invoke-HttpProbe {
    param(
        [Parameter(Mandatory)][uri]$Uri,
        [ValidateSet('GET', 'POST')][string]$Method = 'GET',
        [string]$Json
    )

    $handler = [Net.Http.HttpClientHandler]::new()
    $handler.AllowAutoRedirect = $false
    $client = [Net.Http.HttpClient]::new($handler)
    $client.Timeout = [TimeSpan]::FromSeconds($TimeoutSeconds)
    $request = [Net.Http.HttpRequestMessage]::new([Net.Http.HttpMethod]::$Method, $Uri)
    $response = $null
    try {
        if ($null -ne $Json) {
            $request.Content = [Net.Http.StringContent]::new(
                $Json, [Text.Encoding]::UTF8, 'application/json'
            )
        }
        $response = $client.Send($request)
        return [ordered]@{
            statusCode = [int]$response.StatusCode
            location = if ($null -eq $response.Headers.Location) { $null } else { [string]$response.Headers.Location }
        }
    } finally {
        $request.Dispose()
        if ($null -ne $response) {
            $response.Dispose()
        }
        $client.Dispose()
        $handler.Dispose()
    }
}

$modern = Invoke-TlsHandshake -Protocol (
    [Security.Authentication.SslProtocols]::Tls12 -bor [Security.Authentication.SslProtocols]::Tls13
) -ValidateCertificate $true
if (-not $modern.accepted) {
    throw "Falha ao negociar TLS 1.2/1.3 com certificado confiável: $($modern.errorType)."
}

$certificate = $modern.certificate
if ($null -eq $certificate) {
    throw 'O servidor não apresentou certificado TLS.'
}
$now = [DateTimeOffset]::UtcNow
if ($certificate.NotBefore.ToUniversalTime() -gt $now.UtcDateTime -or
        $certificate.NotAfter.ToUniversalTime() -le $now.UtcDateTime) {
    throw 'O certificado apresentado não está dentro do período de validade.'
}

$legacyResults = [ordered]@{}
foreach ($legacy in @(
        [Security.Authentication.SslProtocols]::Tls,
        [Security.Authentication.SslProtocols]::Tls11)) {
    $probe = Invoke-TlsHandshake -Protocol $legacy -ValidateCertificate $false
    $legacyResults[[string]$legacy] = if ($probe.accepted) { 'ACCEPTED' } else { 'CLIENT_HANDSHAKE_REJECTED' }
    if ($probe.accepted) {
        throw "O servidor aceitou o protocolo obsoleto $legacy."
    }
}

$login = Invoke-HttpProbe -Uri (Join-EndpointUri $BaseUrl '/api/login') -Method POST `
        -Json '{"email":"security-check.invalid@example.com","password":"invalid-placeholder"}'
$refresh = Invoke-HttpProbe -Uri (Join-EndpointUri $BaseUrl '/api/refresh') -Method POST `
        -Json '{"refreshToken":"invalid-placeholder"}'
$protected = Invoke-HttpProbe -Uri (Join-EndpointUri $BaseUrl '/api/v1/me')
foreach ($probe in @($login, $refresh, $protected)) {
    if ($probe.statusCode -notin @(400, 401, 403)) {
        throw "Fluxo autenticado retornou HTTP $($probe.statusCode); era esperada rejeição 4xx sem credenciais válidas."
    }
}

if ($null -eq $HttpBaseUrl) {
    $httpBuilder = [UriBuilder]::new($BaseUrl)
    $httpBuilder.Scheme = 'http'
    $httpBuilder.Port = 80
    $HttpBaseUrl = $httpBuilder.Uri
}

$plainHttp = try {
    $probe = Invoke-HttpProbe -Uri (Join-EndpointUri $HttpBaseUrl '/api/login') -Method POST `
            -Json '{"email":"security-check.invalid@example.com","password":"invalid-placeholder"}'
    if ($probe.statusCode -notin @(301, 302, 307, 308) -or
            $null -eq $probe.location -or -not $probe.location.StartsWith('https://')) {
        throw "HTTP sem TLS permanece acessível sem redirecionamento seguro (status $($probe.statusCode))."
    }
    [ordered]@{ status = 'REDIRECTED'; statusCode = $probe.statusCode; location = $probe.location }
} catch [Net.Http.HttpRequestException] {
    [ordered]@{ status = 'BLOCKED'; reason = 'A porta HTTP não aceitou conexão.' }
}

[ordered]@{
    status = 'SUCCESS'
    url = $BaseUrl.AbsoluteUri
    protocol = $modern.negotiatedProtocol
    cipher = $modern.cipher
    legacyProtocols = $legacyResults
    legacyProtocolEvidence = 'A falha do handshake pelo cliente deve ser complementada pela configuração ou scanner TLS do servidor.'
    certificateSubject = $certificate.Subject
    certificateIssuer = $certificate.Issuer
    certificateExpiresAt = $certificate.NotAfter.ToUniversalTime().ToString('o')
    authenticatedFlows = [ordered]@{
        loginStatus = $login.statusCode
        refreshStatus = $refresh.statusCode
        protectedEndpointStatus = $protected.statusCode
    }
    plainHttp = $plainHttp
    checkedAt = $now.ToString('o')
} | ConvertTo-Json -Depth 5
