param([switch]$NoBuild, [switch]$ValidateOnly)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Path $PSScriptRoot -Parent
$compose = @('compose', '--project-directory', $projectRoot, '-f', (Join-Path $projectRoot 'compose.yaml'))
$dockerMemory = & docker info --format '{{.MemTotal}}'
if ($LASTEXITCODE -ne 0) { throw 'Docker Desktop is not available.' }
if ([long]$dockerMemory -lt 4GB) {
    $compose += @('-f', (Join-Path $projectRoot 'compose.low-memory.yaml'))
    Write-Host 'Docker has less than 4 GiB RAM; using the low-memory Compose settings.'
}
$configuration = & docker @compose config --format json
if ($LASTEXITCODE -ne 0) { throw 'Invalid Compose configuration. Check the .env files.' }
$model = $configuration | ConvertFrom-Json

$services = @('auth-service', 'user-service', 'device-service', 'monitoring-service', 'websocket-service', 'customer-support-service')
foreach ($service in $services) {
    $environment = $model.services.$service.environment
    $required = @('SERVER_PORT', 'JWT_ISSUER')
    if ($service -ne 'auth-service') { $required += @('JWT_JWKS_URI') }
    if ($service -ne 'websocket-service') {
        $required += @('DB_URL', 'DB_USERNAME', 'DB_PASSWORD', 'SPRING_PROFILES_ACTIVE')
    }
    if ($service -notin @('monitoring-service', 'websocket-service', 'customer-support-service')) {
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
    if ($service -eq 'websocket-service') {
        $required += @('DATA_RABBITMQ_HOST', 'RABBITMQ_USERNAME', 'RABBITMQ_PASSWORD', 'APP_ALLOWED_ORIGINS')
    }
    if ($service -eq 'customer-support-service') {
        $required += @('DATA_RABBITMQ_HOST', 'RABBITMQ_USERNAME', 'RABBITMQ_PASSWORD', 'GEMINI_MODEL')
    }
    foreach ($key in $required) {
        if ([string]::IsNullOrWhiteSpace($environment.$key)) { throw "Missing $key in $service/.env." }
    }
    if ($service -in @('user-service', 'device-service', 'monitoring-service', 'customer-support-service') -and
        $environment.SPRING_PROFILES_ACTIVE -notmatch '(^|,)messaging(,|$)') {
        throw "$service requires the messaging profile for synchronization."
    }
}
$issuers = @($services | ForEach-Object { $model.services.$_.environment.JWT_ISSUER } | Select-Object -Unique)
if ($issuers.Count -ne 1 -or -not $issuers[0]) {
    throw 'All backend services must use the same JWT_ISSUER.'
}
foreach ($service in $services | Where-Object { $_ -ne 'auth-service' }) {
    if ($model.services.$service.environment.JWT_SECRET) {
        throw "$service/.env still sets JWT_SECRET. Tokens are now RS256: remove it and set JWT_JWKS_URI."
    }
}
$broker = $model.services.'sync-rabbitmq'.environment
if ($model.services.'load-balancing-service'.environment.MONITORING_REPLICAS -ne '3') {
    throw 'The demo topology requires MONITORING_REPLICAS=3.'
}
if ($broker.RABBITMQ_DEFAULT_PASS -ne $model.services.'data-rabbitmq'.environment.RABBITMQ_DEFAULT_PASS) {
    throw 'Both RabbitMQ brokers must have the same password.'
}
foreach ($service in @('user-service', 'device-service', 'monitoring-service', 'websocket-service', 'customer-support-service')) {
    $environment = $model.services.$service.environment
    if ($environment.RABBITMQ_USERNAME -ne $broker.RABBITMQ_DEFAULT_USER -or
        $environment.RABBITMQ_PASSWORD -ne $broker.RABBITMQ_DEFAULT_PASS) {
        throw "$service RabbitMQ credentials do not match messaging/.env."
    }
}
$router = $model.services.'load-balancing-service'.environment
if ($router.RABBITMQ_USERNAME -ne $broker.RABBITMQ_DEFAULT_USER -or
    $router.RABBITMQ_PASSWORD -ne $broker.RABBITMQ_DEFAULT_PASS) {
    throw 'Load-balancing-service RabbitMQ credentials do not match messaging/.env.'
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

$existingNetworks = @(& docker network ls --format '{{.Name}}')
if ($LASTEXITCODE -ne 0) { throw 'Could not list Docker networks.' }
foreach ($network in $model.networks.PSObject.Properties.Value) {
    if ($network.external) {
        if ($existingNetworks -notcontains $network.name) {
            & docker network create $network.name | Out-Null
            if ($LASTEXITCODE -ne 0) { throw "Cannot create network $($network.name)." }
            $existingNetworks += $network.name
        }
    }
}
$existingVolumes = @(& docker volume ls --format '{{.Name}}')
if ($LASTEXITCODE -ne 0) { throw 'Could not list Docker volumes.' }
foreach ($volume in $model.volumes.PSObject.Properties.Value) {
    if ($volume.external) {
        if ($existingVolumes -notcontains $volume.name) {
            & docker volume create $volume.name | Out-Null
            if ($LASTEXITCODE -ne 0) { throw "Cannot create volume $($volume.name)." }
            $existingVolumes += $volume.name
        }
    }
}

Write-Host "Starting Compose project: $($model.name)"
if (-not $NoBuild) {
    & docker @compose build
    if ($LASTEXITCODE -ne 0) { throw 'Image build failed. Inspect the Docker build output.' }
}

$stages = @(
    ,@('auth-db', 'user-db', 'device-db', 'monitoring-db', 'support-db', 'data-rabbitmq', 'sync-rabbitmq')
    ,@('user-service')
    ,@('load-balancing-service')
    ,@('monitoring-service', 'monitoring-2', 'monitoring-3')
    ,@('websocket-service')
    ,@('customer-support-service')
    ,@('device-service')
    ,@('auth-service')
    ,@('frontend')
    ,@('simulator', 'simulator-2', 'simulator-3')
    ,@('reverse-proxy')
)
foreach ($stage in $stages) {
    Write-Host "Starting: $($stage -join ', ')"
    & docker @compose up -d --wait --wait-timeout 300 @stage
    if ($LASTEXITCODE -ne 0) { throw "Startup failed while starting $($stage -join ', '). Inspect docker compose logs." }
}
Write-Host "Application ready: $($model.services.'auth-service'.environment.FRONTEND_BASE_URL)/login"
