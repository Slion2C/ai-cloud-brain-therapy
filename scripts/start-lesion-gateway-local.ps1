$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$python = 'C:\Users\Administrator\.cache\codex-runtimes\codex-primary-runtime\dependencies\python\python.exe'
$packages = Join-Path $env:TEMP 'cloudbrain-lesion-python'
$envFile = Join-Path $env:TEMP 'cloudbrain-lesion-gateway.env'
$data = Join-Path $env:TEMP 'cloudbrain-lesion-data'
$stdout = Join-Path $env:TEMP 'cloudbrain-lesion-gateway.out.log'
$stderr = Join-Path $env:TEMP 'cloudbrain-lesion-gateway.err.log'
New-Item -ItemType Directory -Force $data | Out-Null
foreach ($line in Get-Content $envFile) {
    if ($line -match '^([^=]+)=(.*)$') {
        Set-Item -Path ('Env:' + $matches[1]) -Value $matches[2]
    }
}
$env:LESION_DATA_DIR = $data
$env:LESION_GPU_URL = 'http://127.0.0.1:8097'
$env:PYTHONPATH = "$packages;$repo\services\lesion-imaging"
Remove-Item $stdout, $stderr -Force -ErrorAction SilentlyContinue
Start-Process -FilePath $python -ArgumentList '-m','uvicorn','lesion.app:app','--host','127.0.0.1','--port','8096','--workers','1','--no-access-log' -WorkingDirectory (Join-Path $repo 'services/lesion-imaging') -WindowStyle Hidden -RedirectStandardOutput $stdout -RedirectStandardError $stderr | Out-Null
Start-Sleep -Seconds 3
if (-not (Get-NetTCPConnection -State Listen -LocalPort 8096 -ErrorAction SilentlyContinue)) {
    Get-Content $stderr -ErrorAction SilentlyContinue
    exit 1
}
Write-Output 'lesion gateway listening on 127.0.0.1:8096'
