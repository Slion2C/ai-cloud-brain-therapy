param(
  [string]$ProjectRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path,
  [string]$MysqlUsername = $env:MYSQL_USERNAME,
  [string]$MysqlPassword = $env:MYSQL_PASSWORD,
  [string]$MysqlUrl = $env:MYSQL_URL,
  [switch]$Visible,
  [switch]$StopExisting,
  [switch]$SkipCommonInstall,
  [switch]$SkipPrerequisiteCheck,
  [switch]$StartDockerDeps,
  [switch]$IncludeBusinessService,
  [switch]$StatusOnly,
  [switch]$DryRun
)

$ErrorActionPreference = "Stop"

# ─── 加载同级 .env 文件（仅设置尚未存在的环境变量） ───
$envFile = Join-Path $PSScriptRoot ".env"
if (Test-Path $envFile) {
  Get-Content $envFile | ForEach-Object {
    if ($_ -match '^\s*([A-Za-z_][A-Za-z0-9_]*)=(.*)$') {
      $key = $Matches[1].Trim()
      $val = $Matches[2].Trim()
      if (-not (Test-Path "env:$key")) {
        Set-Item -Path "env:$key" -Value $val
      }
    }
  }
  Write-Host "[OK] 已加载 $envFile" -ForegroundColor Green
}

# 从环境变量刷新参数（.env 加载后可能新增了值）
if (-not $MysqlUsername) { $MysqlUsername = $env:MYSQL_USERNAME }
if (-not $MysqlPassword) { $MysqlPassword = $env:MYSQL_PASSWORD }
if (-not $MysqlUrl) { $MysqlUrl = $env:MYSQL_URL }

$backendDir = Join-Path $ProjectRoot "backend"
$logDir = Join-Path $backendDir "logs"
$pidFile = Join-Path $logDir "backend-services.pids.json"

if (-not (Test-Path $backendDir)) {
  throw "Backend directory not found: $backendDir"
}

New-Item -Path $logDir -ItemType Directory -Force | Out-Null

function Write-Step {
  param([string]$Message)
  Write-Host ""
  Write-Host "== $Message ==" -ForegroundColor Cyan
}

function Write-Ok {
  param([string]$Message)
  Write-Host "[OK] $Message" -ForegroundColor Green
}

function Write-Warn {
  param([string]$Message)
  Write-Host "[WARN] $Message" -ForegroundColor Yellow
}

function Write-Fail {
  param([string]$Message)
  Write-Host "[FAIL] $Message" -ForegroundColor Red
}

function ConvertTo-SingleQuotedPowerShell {
  param([string]$Value)
  return "'" + ($Value -replace "'", "''") + "'"
}

function Test-TcpPort {
  param(
    [string]$HostName = "localhost",
    [int]$Port,
    [int]$TimeoutMs = 800
  )

  $client = New-Object System.Net.Sockets.TcpClient
  try {
    $async = $client.BeginConnect($HostName, $Port, $null, $null)
    if (-not $async.AsyncWaitHandle.WaitOne($TimeoutMs, $false)) {
      return $false
    }
    $client.EndConnect($async)
    return $true
  }
  catch {
    return $false
  }
  finally {
    $client.Close()
  }
}

function Get-PortProcessIds {
  param([int]$Port)
  try {
    return @(Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue |
      Select-Object -ExpandProperty OwningProcess -Unique)
  }
  catch {
    return @()
  }
}

function Stop-PortProcess {
  param(
    [int]$Port,
    [string]$ServiceName
  )

  $pids = Get-PortProcessIds -Port $Port
  foreach ($pid in $pids) {
    if ($pid -and $pid -ne $PID) {
      if ($DryRun) {
        Write-Warn "Dry run: would stop PID $pid on port $Port for $ServiceName"
      }
      else {
        Write-Warn "Stopping PID $pid on port $Port for $ServiceName"
        Stop-Process -Id $pid -Force -ErrorAction SilentlyContinue
      }
    }
  }
}

function Wait-Port {
  param(
    [string]$ServiceName,
    [int]$Port,
    [int]$TimeoutSeconds = 90
  )

  if ($DryRun) {
    Write-Ok "Dry run: skip waiting for $ServiceName on port $Port"
    return $true
  }

  $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
  while ((Get-Date) -lt $deadline) {
    if (Test-TcpPort -Port $Port) {
      Write-Ok "$ServiceName is listening on port $Port"
      return $true
    }
    Start-Sleep -Seconds 2
  }

  Write-Fail "$ServiceName did not open port $Port within $TimeoutSeconds seconds"
  return $false
}

function Assert-CommandExists {
  param([string]$Name)
  if (-not (Get-Command $Name -ErrorAction SilentlyContinue)) {
    throw "Required command not found in PATH: $Name"
  }
}

function Show-Status {
  param([array]$Services)

  Write-Step "Backend port status"
  foreach ($service in $Services) {
    $open = Test-TcpPort -Port $service.Port
    $pids = Get-PortProcessIds -Port $service.Port
    $status = if ($open) { "LISTENING" } else { "CLOSED" }
    $pidText = if ($pids.Count -gt 0) { ($pids -join ",") } else { "-" }
    "{0,-22} {1,5} {2,-10} PID={3}" -f $service.Name, $service.Port, $status, $pidText
  }
}

function Start-DockerDependencyIfNeeded {
  param(
    [string]$ContainerName,
    [string]$Image,
    [int]$Port,
    [string[]]$RunArgs
  )

  if (Test-TcpPort -Port $Port) {
    Write-Ok "$ContainerName dependency already listens on port $Port"
    return
  }

  if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    Write-Warn "Docker is not available. Skip $ContainerName."
    return
  }

  if ($DryRun) {
    Write-Warn "Dry run: would start docker container $ContainerName"
    return
  }

  $existing = docker ps -a --format "{{.Names}}" | Where-Object { $_ -eq $ContainerName }
  if ($existing) {
    docker start $ContainerName | Out-Null
  }
  else {
    docker run -d --name $ContainerName @RunArgs $Image | Out-Null
  }

  Wait-Port -ServiceName $ContainerName -Port $Port -TimeoutSeconds 60 | Out-Null
}

function Invoke-CommonInstall {
  if ($SkipCommonInstall) {
    Write-Warn "Skip common-service-lib install"
    return
  }

  $logPath = Join-Path $logDir "common-service-lib.install.log"
  Write-Step "Install common-service-lib"
  if ($DryRun) {
    Write-Ok "Dry run: mvn -pl common-service-lib -DskipTests install"
    return
  }

  Push-Location $backendDir
  try {
    & mvn -pl common-service-lib -DskipTests install *> $logPath
    if ($LASTEXITCODE -ne 0) {
      throw "common-service-lib install failed. See log: $logPath"
    }
  }
  finally {
    Pop-Location
  }
  Write-Ok "common-service-lib installed. Log: $logPath"
}

function Start-ServiceModule {
  param(
    [hashtable]$Service,
    [hashtable]$CommonEnv
  )

  $name = $Service.Name
  $port = [int]$Service.Port
  $logPath = Join-Path $logDir "$name.run.log"

  if (Test-TcpPort -Port $port) {
    if ($StopExisting) {
      Stop-PortProcess -Port $port -ServiceName $name
      Start-Sleep -Seconds 2
    }
    else {
      $pids = Get-PortProcessIds -Port $port
      Write-Warn "$name skipped because port $port is already listening. PIDs: $($pids -join ',')"
      return [pscustomobject]@{
        service = $name
        port = $port
        pid = if ($pids.Count -gt 0) { $pids[0] } else { $null }
        log = $logPath
        status = "already-running"
        startedAt = (Get-Date).ToString("s")
      }
    }
  }

  $envLines = New-Object System.Collections.Generic.List[string]
  foreach ($key in $CommonEnv.Keys) {
    if ($null -ne $CommonEnv[$key] -and "$($CommonEnv[$key])" -ne "") {
      $envLines.Add("`$env:$key = $(ConvertTo-SingleQuotedPowerShell -Value "$($CommonEnv[$key])")")
    }
  }
  foreach ($key in $Service.Env.Keys) {
    $envLines.Add("`$env:$key = $(ConvertTo-SingleQuotedPowerShell -Value "$($Service.Env[$key])")")
  }

  $command = @"
`$ErrorActionPreference = 'Continue'
Set-Location -LiteralPath $(ConvertTo-SingleQuotedPowerShell -Value $backendDir)
$($envLines -join "`r`n")
mvn -pl $name spring-boot:run *> $(ConvertTo-SingleQuotedPowerShell -Value $logPath)
"@

  if ($DryRun) {
    Write-Ok "Dry run: would start $name on port $port. Log: $logPath"
    return [pscustomobject]@{
      service = $name
      port = $port
      pid = $null
      log = $logPath
      status = "dry-run"
      startedAt = (Get-Date).ToString("s")
    }
  }

  $encoded = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($command))
  $windowStyle = if ($Visible) { "Normal" } else { "Hidden" }
  $process = Start-Process -FilePath "powershell.exe" `
    -ArgumentList @("-NoProfile", "-ExecutionPolicy", "Bypass", "-EncodedCommand", $encoded) `
    -WindowStyle $windowStyle `
    -PassThru

  Write-Ok "Started $name on port $port. PID=$($process.Id). Log: $logPath"
  return [pscustomobject]@{
    service = $name
    port = $port
    pid = $process.Id
    log = $logPath
    status = "started"
    startedAt = (Get-Date).ToString("s")
  }
}

$services = @(
  @{ Name = "registry-service"; Port = 8761; Wait = 90; Env = @{ REGISTRY_PORT = "8761" } },
  @{ Name = "config-service"; Port = 8888; Wait = 90; Env = @{ CONFIG_PORT = "8888"; CONFIG_PROFILE = "native"; CONFIG_REPO_PATH = "file:../config-repo" } },
  @{ Name = "admin-service"; Port = 8089; Wait = 180; Env = @{ ADMIN_SERVICE_PORT = "8089" } },
  @{ Name = "auth-service"; Port = 8082; Wait = 120; Env = @{ AUTH_SERVICE_PORT = "8082" } },
  @{ Name = "ai-service"; Port = 8083; Wait = 120; Env = @{ AI_SERVICE_PORT = "8083" } },
  @{ Name = "notification-service"; Port = 8084; Wait = 120; Env = @{ NOTIFICATION_SERVICE_PORT = "8084" } },
  @{ Name = "registration-service"; Port = 8085; Wait = 120; Env = @{ REGISTRATION_SERVICE_PORT = "8085" } },
  @{ Name = "outpatient-service"; Port = 8086; Wait = 120; Env = @{ OUTPATIENT_SERVICE_PORT = "8086" } },
  @{ Name = "prescription-service"; Port = 8087; Wait = 120; Env = @{ PRESCRIPTION_SERVICE_PORT = "8087" } },
  @{ Name = "inspection-service"; Port = 8088; Wait = 120; Env = @{ INSPECTION_SERVICE_PORT = "8088" } },
  @{ Name = "gateway-service"; Port = 8080; Wait = 120; Env = @{ GATEWAY_PORT = "8080" } }
)

if ($IncludeBusinessService) {
  $services = @(
    $services[0],
    $services[1],
    @{ Name = "business-service"; Port = 8081; Wait = 120; Env = @{ BUSINESS_PORT = "8081" } }
  ) + $services[2..($services.Count - 1)]
}

if ($StatusOnly) {
  Show-Status -Services $services
  return
}

if (-not $SkipPrerequisiteCheck) {
  Write-Step "Prerequisite check"
  Assert-CommandExists -Name "mvn"
  Write-Ok "Maven is available"

  if (-not (Test-TcpPort -Port 3306)) {
    $mysqlService = Get-Service *mysql* -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($mysqlService -and $mysqlService.Status -ne "Running") {
      if ($DryRun) {
        Write-Warn "Dry run: would start MySQL service $($mysqlService.Name)"
      }
      else {
        try {
          Start-Service -Name $mysqlService.Name
          Start-Sleep -Seconds 3
        }
        catch {
          Write-Warn "Could not start MySQL service automatically: $($_.Exception.Message)"
        }
      }
    }
  }

  if (Test-TcpPort -Port 3306) {
    Write-Ok "MySQL port 3306 is reachable"
  }
  else {
    Write-Warn "MySQL port 3306 is not reachable. Backend services may fail until MySQL starts."
  }

  if (Test-TcpPort -Port 6379) {
    Write-Ok "Redis port 6379 is reachable"
  }
  else {
    Write-Warn "Redis port 6379 is not reachable. Notification cluster features may degrade."
  }

  if (Test-TcpPort -Port 8000) {
    Write-Ok "Chroma port 8000 is reachable"
  }
  else {
    Write-Warn "Chroma port 8000 is not reachable. RAG vector sync may degrade."
  }
}

if ($StartDockerDeps) {
  Write-Step "Optional Docker dependencies"
  Start-DockerDependencyIfNeeded -ContainerName "cloudbrain-redis" -Image "redis:7" -Port 6379 -RunArgs @("-p", "6379:6379")
  Start-DockerDependencyIfNeeded -ContainerName "cloudbrain-chroma" -Image "chromadb/chroma:0.5.23" -Port 8000 -RunArgs @("-p", "8000:8000", "-v", "cloudbrain-chroma-data-v1:/chroma/chroma")
}

if (-not $MysqlUsername) { $MysqlUsername = "root" }
if (-not $MysqlPassword) { $MysqlPassword = "root" }

$commonEnv = [ordered]@{
  CONFIG_IMPORT = "optional:configserver:http://localhost:8888"
  CONFIG_SERVER_URL = "http://localhost:8888"
  CONFIG_PROFILE = "native"
  CONFIG_REPO_PATH = "file:../config-repo"
  EUREKA_DEFAULT_ZONE = "http://localhost:8761/eureka/"
  EUREKA_SERVER_URL = "http://localhost:8761/eureka/"
  MYSQL_USERNAME = $MysqlUsername
  MYSQL_PASSWORD = $MysqlPassword
  MYSQL_TEST_USERNAME = $env:MYSQL_TEST_USERNAME
  MYSQL_TEST_PASSWORD = $env:MYSQL_TEST_PASSWORD
  REDIS_HOST = if ($env:REDIS_HOST) { $env:REDIS_HOST } else { "localhost" }
  REDIS_PORT = if ($env:REDIS_PORT) { $env:REDIS_PORT } else { "6379" }
  CHROMA_BASE_URL = if ($env:CHROMA_BASE_URL) { $env:CHROMA_BASE_URL } else { "http://localhost:8000" }
  CHROMA_COLLECTION = if ($env:CHROMA_COLLECTION) { $env:CHROMA_COLLECTION } else { "cloudbrain_triage" }
}

if ($MysqlUrl) {
  $commonEnv["MYSQL_URL"] = $MysqlUrl
}

$optionalEnvKeys = @(
  "JWT_SECRET",
  "JWT_KEY_ID_CURRENT",
  "JWT_SECRET_CURRENT",
  "JWT_KEY_ID_PREVIOUS",
  "JWT_SECRET_PREVIOUS",
  "INTERNAL_SIGNATURE_SECRET",
  "INTERNAL_SIGNATURE_KEY_ID_CURRENT",
  "INTERNAL_SIGNATURE_SECRET_CURRENT",
  "INTERNAL_SIGNATURE_KEY_ID_PREVIOUS",
  "INTERNAL_SIGNATURE_SECRET_PREVIOUS",
  "LLM_BASE_URL",
  "LLM_MODEL",
  "LLM_API_KEY",
  "SILICONFLOW_BASE_URL",
  "SILICONFLOW_API_KEY",
  "SILICONFLOW_EMBEDDING_MODEL",
  "RAG_SYNC_ON_STARTUP"
)

foreach ($key in $optionalEnvKeys) {
  if (Test-Path "env:$key") {
    $commonEnv[$key] = (Get-Item "env:$key").Value
  }
}

Write-Step "Backend one-click startup"
Write-Host "Project root: $ProjectRoot"
Write-Host "Backend dir : $backendDir"
Write-Host "Log dir     : $logDir"

Invoke-CommonInstall

$started = New-Object System.Collections.Generic.List[object]

Write-Step "Start registry and config"
foreach ($service in $services[0..1]) {
  $started.Add((Start-ServiceModule -Service $service -CommonEnv $commonEnv))
  Wait-Port -ServiceName $service.Name -Port $service.Port -TimeoutSeconds $service.Wait | Out-Null
}

Write-Step "Start admin-service for Flyway migration"
$admin = $services | Where-Object { $_.Name -eq "admin-service" } | Select-Object -First 1
$started.Add((Start-ServiceModule -Service $admin -CommonEnv $commonEnv))
Wait-Port -ServiceName $admin.Name -Port $admin.Port -TimeoutSeconds $admin.Wait | Out-Null

Write-Step "Start business domain services"
$domainServices = $services | Where-Object {
  $_.Name -notin @("registry-service", "config-service", "admin-service", "gateway-service")
}
foreach ($service in $domainServices) {
  $started.Add((Start-ServiceModule -Service $service -CommonEnv $commonEnv))
}
foreach ($service in $domainServices) {
  Wait-Port -ServiceName $service.Name -Port $service.Port -TimeoutSeconds $service.Wait | Out-Null
}

Write-Step "Start gateway-service"
$gateway = $services | Where-Object { $_.Name -eq "gateway-service" } | Select-Object -First 1
$started.Add((Start-ServiceModule -Service $gateway -CommonEnv $commonEnv))
Wait-Port -ServiceName $gateway.Name -Port $gateway.Port -TimeoutSeconds $gateway.Wait | Out-Null

if (-not $DryRun) {
  $started | ConvertTo-Json -Depth 5 | Set-Content -Path $pidFile -Encoding UTF8
}

Show-Status -Services $services

Write-Step "Done"
Write-Host "Gateway:  http://localhost:8080"
Write-Host "Eureka:   http://localhost:8761"
Write-Host "Logs:     $logDir"
Write-Host "PID file: $pidFile"
Write-Host ""
Write-Host "Stop recorded services:"
Write-Host "  .\scripts\backend\stop-backend.ps1"
