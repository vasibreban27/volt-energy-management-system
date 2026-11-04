param([switch]$NoBuild)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Path $PSScriptRoot -Parent
$compose = @('compose', '--project-directory', $projectRoot, '-f', (Join-Path $projectRoot 'compose.yaml'))
$configuration = & docker @compose config --format json
if ($LASTEXITCODE -ne 0) { throw 'Invalid Compose configuration. Check the .env files.' }
$model = $configuration | ConvertFrom-Json

$services = @('auth-service', 'user-service', 'device-service')
foreach ($service in $services) {
    $environment = $model.services.$service.environment
    $required = @('DB_URL', 'DB_USERNAME', 'DB_PASSWORD', 'SERVER_PORT', 'JWT_SECRET', 'JWT_ISSUER',
        'COOKIE_SECURE', 'CORS_ALLOWED_ORIGINS', 'SPRING_PROFILES_ACTIVE')
    if ($service -eq 'auth-service') {
        $required += @('JWT_ACCESS_TOKEN_TTL', 'JWT_REFRESH_TOKEN_TTL', 'USER_SERVICE_BASE_URL', 'FRONTEND_BASE_URL')
        if ($environment.SPRING_PROFILES_ACTIVE -match '(^|,)google(,|$)') {
            $required += @('GOOGLE_CLIENT_ID', 'GOOGLE_CLIENT_SECRET')
        }
    }
    if ($service -eq 'device-service') { $required += 'USER_SERVICE_URL' }
    foreach ($key in $required) {
        if ([string]::IsNullOrWhiteSpace($environment.$key)) { throw "Missing $key in $service/.env." }
    }
}
$secrets = @($services | ForEach-Object { $model.services.$_.environment.JWT_SECRET } | Select-Object -Unique)
$issuers = @($services | ForEach-Object { $model.services.$_.environment.JWT_ISSUER } | Select-Object -Unique)
if ($secrets.Count -ne 1 -or -not $secrets[0] -or $issuers.Count -ne 1 -or -not $issuers[0]) {
    throw 'The three services must use the same JWT_SECRET and JWT_ISSUER.'
}

foreach ($network in $model.networks.PSObject.Properties.Value) {
    if ($network.external) {
        & docker network inspect $network.name *> $null
        if ($LASTEXITCODE -ne 0) {
            & docker network create $network.name | Out-Null
            if ($LASTEXITCODE -ne 0) { throw "Cannot create network $($network.name)." }
        }
    }
}
foreach ($volume in $model.volumes.PSObject.Properties.Value) {
    if ($volume.external) {
        & docker volume inspect $volume.name *> $null
        if ($LASTEXITCODE -ne 0) {
            & docker volume create $volume.name | Out-Null
            if ($LASTEXITCODE -ne 0) { throw "Cannot create volume $($volume.name)." }
        }
    }
}

$arguments = @('up', '-d', '--wait', '--wait-timeout', '300')
if (-not $NoBuild) { $arguments += '--build' }
Write-Host "Starting Compose project: $($model.name)"
& docker @compose @arguments
if ($LASTEXITCODE -ne 0) { throw 'Startup failed. Inspect docker compose logs.' }
Write-Host "Application ready: $($model.services.'auth-service'.environment.FRONTEND_BASE_URL)/login"
