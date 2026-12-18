param([Parameter(Mandatory = $true)][string]$Username)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Path $PSScriptRoot -Parent
$compose = @('compose', '--project-directory', $projectRoot, '-f', (Join-Path $projectRoot 'compose.yaml'))
$configuration = & docker @compose config --format json
if ($LASTEXITCODE -ne 0) { throw 'Invalid Compose configuration.' }
$model = $configuration | ConvertFrom-Json

function Invoke-DatabaseQuery([string]$Service, [string]$Query, [string[]]$Variables) {
    $container = & docker @compose ps -q $Service
    if ($LASTEXITCODE -ne 0 -or -not $container) { throw "Database $Service is not running." }
    $environment = $model.services.$Service.environment
    $arguments = @('exec', '-i', $container, 'psql', '-U', $environment.POSTGRES_USER,
        '-d', $environment.POSTGRES_DB, '-tA', '-v', 'ON_ERROR_STOP=1')
    foreach ($variable in $Variables) { $arguments += @('-v', $variable) }
    $result = $Query | & docker @arguments
    if ($LASTEXITCODE -ne 0) { throw "Database query failed in $Service." }
    return ($result -join "`n").Trim()
}

$userId = Invoke-DatabaseQuery 'user-db' "SELECT id FROM users WHERE username = :'username';" @("username=$Username")
$parsedId = [guid]::Empty
if (-not [guid]::TryParse($userId, [ref]$parsedId)) {
    throw 'User not found. Register an account through the application first.'
}
$active = Invoke-DatabaseQuery 'auth-db' @'
SELECT EXISTS (
    SELECT 1 FROM auth_accounts WHERE user_id = :'userId' AND enabled = true
    AND (password_hash IS NOT NULL OR google_subject IS NOT NULL)
);
'@ @("userId=$userId")
if ($active -ne 't') { throw 'This profile has no active authentication account.' }

$null = Invoke-DatabaseQuery 'user-db' @'
UPDATE users SET role = 'ADMIN', updated_at = now() WHERE id = :'userId';
'@ @("userId=$userId")
Write-Host "Administrator role assigned to $Username. Log out and sign in again."
