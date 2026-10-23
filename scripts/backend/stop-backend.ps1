param(
  [string]$ProjectRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path,
  [switch]$ByPort,
  [switch]$DryRun
)

$ErrorActionPreference = "Stop"

$backendDir = Join-Path $ProjectRoot "backend"
$logDir = Join-Path $backendDir "logs"
$pidFile = Join-Path $logDir "backend-services.pids.json"

$knownServices = @(
  @{ Name = "gateway-service"; Port = 8080 },
  @{ Name = "business-service"; Port = 8081 },
  @{ Name = "auth-service"; Port = 8082 },
  @{ Name = "ai-service"; Port = 8083 },
  @{ Name = "notification-service"; Port = 8084 },
  @{ Name = "registration-service"; Port = 8085 },
  @{ Name = "outpatient-service"; Port = 8086 },
  @{ Name = "prescription-service"; Port = 8087 },
  @{ Name = "inspection-service"; Port = 8088 },
  @{ Name = "admin-service"; Port = 8089 },
  @{ Name = "config-service"; Port = 8888 },
  @{ Name = "registry-service"; Port = 8761 }
)

function Write-Step {
  param([string]$Message)
  Write-Host ""
  Write-Host "== $Message ==" -ForegroundColor Cyan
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

function Stop-PidSafe {
  param(
    [int]$ProcessId,
    [string]$Reason
  )

  if (-not $ProcessId -or $ProcessId -eq $PID) {
    return
  }

  $process = Get-Process -Id $ProcessId -ErrorAction SilentlyContinue
  if (-not $process) {
    return
  }

  if ($DryRun) {
    Write-Host "[DRY] Would stop PID $ProcessId ($($process.ProcessName)) for $Reason" -ForegroundColor Yellow
  }
  else {
    Write-Host "[STOP] PID $ProcessId ($($process.ProcessName)) for $Reason" -ForegroundColor Yellow
    Stop-Process -Id $ProcessId -Force -ErrorAction SilentlyContinue
  }
}

Write-Step "Stop backend services"

if (Test-Path $pidFile) {
  $records = Get-Content -Path $pidFile -Raw | ConvertFrom-Json
  foreach ($record in $records) {
    if ($record.pid) {
      Stop-PidSafe -ProcessId ([int]$record.pid) -Reason $record.service
    }
  }
}
else {
  Write-Host "[WARN] PID file not found: $pidFile" -ForegroundColor Yellow
}

if ($ByPort) {
  Write-Step "Stop listeners by known backend ports"
  foreach ($service in $knownServices) {
    $pids = Get-PortProcessIds -Port $service.Port
    foreach ($portPid in $pids) {
      Stop-PidSafe -ProcessId ([int]$portPid) -Reason "$($service.Name) port $($service.Port)"
    }
  }
}

if (-not $DryRun -and (Test-Path $pidFile)) {
  Remove-Item -LiteralPath $pidFile -Force -ErrorAction SilentlyContinue
}

Write-Host ""
Write-Host "Done."
