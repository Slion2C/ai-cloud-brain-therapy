param(
  [string]$EnvFile = "deploy/.env",
  [string]$SecretsDir = "deploy/lesion-secrets"
)

$ErrorActionPreference = "Stop"
if (-not (Test-Path -LiteralPath $EnvFile)) { throw "Missing $EnvFile; copy deploy/lesion.env.example and fill it locally." }
$values = @{}
Get-Content -LiteralPath $EnvFile | ForEach-Object {
  if ($_ -match '^\s*([A-Za-z_][A-Za-z0-9_]*)=(.*)$') { $values[$Matches[1]] = $Matches[2].Trim() }
}
foreach ($name in @('LESION_SERVICE_TOKEN','LESION_GPU_TOKEN')) {
  if (-not $values.ContainsKey($name) -or $values[$name].Length -lt 32 -or $values[$name] -match '^REPLACE_') {
    throw "$name must be a local random token with at least 32 characters."
  }
}
if ($values['LESION_SERVICE_TOKEN'] -eq $values['LESION_GPU_TOKEN']) { throw 'Gateway and GPU tokens must differ.' }
if ($values['LESION_ENABLED'] -eq 'true') {
  foreach ($file in @("$SecretsDir/id_ed25519", "$SecretsDir/known_hosts")) {
    if (-not (Test-Path -LiteralPath $file)) { throw "Missing SSH file: $file" }
  }
  if (-not $values.ContainsKey('LESION_SSH_HOST') -or $values['LESION_SSH_HOST'] -match '^REPLACE_') { throw 'LESION_SSH_HOST is not configured.' }
  if (-not $values.ContainsKey('LESION_SSH_PORT') -or $values['LESION_SSH_PORT'] -notmatch '^\d+$') { throw 'LESION_SSH_PORT is invalid.' }
}
$resolvedEnv = (Resolve-Path -LiteralPath $EnvFile).Path
$oldComposeEnv = $env:CLOUDBRAIN_ENV_FILE
$env:CLOUDBRAIN_ENV_FILE = $resolvedEnv
try {
  docker compose --env-file $resolvedEnv -f deploy/docker-compose.yml -f deploy/docker-compose.lesion.yml config --quiet
  if ($LASTEXITCODE -ne 0) { throw 'Docker Compose validation failed.' }
} finally {
  if ($null -eq $oldComposeEnv) { Remove-Item Env:CLOUDBRAIN_ENV_FILE -ErrorAction SilentlyContinue }
  else { $env:CLOUDBRAIN_ENV_FILE = $oldComposeEnv }
}
Write-Output 'lesion gateway preflight: PASS'
