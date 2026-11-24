param([switch]$NoBuild, [switch]$ValidateOnly)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Path $PSScriptRoot -Parent
$compose = @('compose', '--project-directory', $projectRoot, '-f', (Join-Path $projectRoot 'compose.yaml'))
$configuration = & docker @compose config --format json
if ($LASTEXITCODE -ne 0) { throw 'Invalid Compose configuration. Check the .env files.' }
$model = $configuration | ConvertFrom-Json

$services = @('auth-service', 'user-service', 'device-service', 'monitoring-service')
foreach ($service in $services) {
    $environment = $model.services.$service.environment
    $required = @('DB_URL', 'DB_USERNAME', 'DB_PASSWORD', 'SERVER_PORT', 'JWT_SECRET', 'JWT_ISSUER',
        'SPRING_PROFILES_ACTIVE')
    if ($service -ne 'monitoring-service') {
        $required += @('COOKIE_SECURE', 'CORS_ALLOWED_ORIGINS')
    }
    if ($service -eq 'auth-service') {
        $required += @('JWT_ACCESS_TOKEN_TTL', 'JWT_REFRESH_TOKEN_TTL', 'USER_SERVICE_BASE_URL', 'DEVICE_SERVICE_BASE_URL', 'FRONTEND_BASE_URL')
        if ($environment.SPRING_PROFILES_ACTIVE -match '(^|,)google(,|$)') {
            $required += @('GOOGLE_CLIENT_ID', 'GOOGLE_CLIENT_SECRET')
        }
    }
    if ($service -eq 'device-service') {
        $required += @('USER_SERVICE_URL', 'SYNC_RABBITMQ_HOST', 'RABBITMQ_USERNAME', 'RABBITMQ_PASSWORD')
    }
    if ($service -eq 'user-service') {
        $required += @('SYNC_RABBITMQ_HOST', 'RABBITMQ_USERNAME', 'RABBITMQ_PASSWORD')
    }
    if ($service -eq 'monitoring-service') {
        $required += @('DATA_RABBITMQ_HOST', 'SYNC_RABBITMQ_HOST', 'RABBITMQ_USERNAME', 'RABBITMQ_PASSWORD')
    }
    foreach ($key in $required) {
        if ([string]::IsNullOrWhiteSpace($environment.$key)) { throw "Missing $key in $service/.env." }
    }
    if ($service -in @('user-service', 'device-service', 'monitoring-service') -and
        $environment.SPRING_PROFILES_ACTIVE -notmatch '(^|,)messaging(,|$)') {
        throw "$service requires the messaging profile for synchronization."
    }
}
$secrets = @($services | ForEach-Object { $model.services.$_.environment.JWT_SECRET } | Select-Object -Unique)
$issuers = @($services | ForEach-Object { $model.services.$_.environment.JWT_ISSUER } | Select-Object -Unique)
if ($secrets.Count -ne 1 -or -not $secrets[0] -or $issuers.Count -ne 1 -or -not $issuers[0]) {
    throw 'All backend services must use the same JWT_SECRET and JWT_ISSUER.'
}
$broker = $model.services.'sync-rabbitmq'.environment
if ($broker.RABBITMQ_DEFAULT_PASS -ne $model.services.'data-rabbitmq'.environment.RABBITMQ_DEFAULT_PASS) {
    throw 'Both RabbitMQ brokers must have the same password.'
}
foreach ($service in @('user-service', 'device-service', 'monitoring-service')) {
    $environment = $model.services.$service.environment
    if ($environment.RABBITMQ_USERNAME -ne $broker.RABBITMQ_DEFAULT_USER -or
        $environment.RABBITMQ_PASSWORD -ne $broker.RABBITMQ_DEFAULT_PASS) {
        throw "$service RabbitMQ credentials do not match messaging/.env."
    }
}
$simulator = $model.services.simulator.environment
foreach ($key in @('DATA_RABBITMQ_HOST', 'SYNC_RABBITMQ_HOST', 'RABBITMQ_USERNAME', 'RABBITMQ_PASSWORD', 'SAMPLE_INTERVAL')) {
    if ([string]::IsNullOrWhiteSpace($simulator.$key)) { throw "Missing $key in simulator/.env." }
}
if ($simulator.RABBITMQ_USERNAME -ne $broker.RABBITMQ_DEFAULT_USER -or
    $simulator.RABBITMQ_PASSWORD -ne $broker.RABBITMQ_DEFAULT_PASS) {
    throw 'Simulator RabbitMQ credentials do not match messaging/.env.'
}
if ($ValidateOnly) {
    Write-Host 'Compose and environment configuration are valid.'
    return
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

Write-Host "Starting Compose project: $($model.name)"
if (-not $NoBuild) {
    & docker @compose build
    if ($LASTEXITCODE -ne 0) { throw 'Image build failed. Inspect the Docker build output.' }
}

$stages = @(
    ,@('auth-db', 'user-db', 'device-db', 'monitoring-db', 'data-rabbitmq', 'sync-rabbitmq')
    ,@('user-service')
    ,@('monitoring-service')
    ,@('device-service')
    ,@('auth-service')
    ,@('frontend')
    ,@('simulator')
    ,@('reverse-proxy')
)
foreach ($stage in $stages) {
    Write-Host "Starting: $($stage -join ', ')"
    & docker @compose up -d --wait --wait-timeout 300 @stage
    if ($LASTEXITCODE -ne 0) { throw "Startup failed while starting $($stage -join ', '). Inspect docker compose logs." }
}
Write-Host "Application ready: $($model.services.'auth-service'.environment.FRONTEND_BASE_URL)/login"
