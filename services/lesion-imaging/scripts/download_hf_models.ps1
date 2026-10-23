param(
    [Parameter(Mandatory = $true)]
    [string]$Root
)

$ErrorActionPreference = 'Stop'
$models = @(
    @{ Name = 'detector'; Repo = 'MONAI/lung_nodule_ct_detection'; Revision = '9d6622fda0e52be0a4155fed2e0afb9c17bcd80b' },
    @{ Name = 'encoder'; Repo = 'lion-ai/MedImageInsights'; Revision = '8b332dbcc542ca6b84b955269e547533960ab197' },
    @{ Name = 'reranker'; Repo = 'BAAI/bge-reranker-v2-m3'; Revision = '953dc6f6f85a1b2dbfca4c34a2796e7dde08d41e' }
)

function Test-IgnoredFile([string]$Path) {
    return $Path -match '(^|/)\.idea/' -or
        $Path -match '(^|/)\.git/' -or
        $Path -match '\.(onnx|ts|h5)$' -or
        $Path -in @('.gitattributes', '.gitignore', '.python-version', 'uv.lock')
}

New-Item -ItemType Directory -Force -Path $Root | Out-Null
foreach ($model in $models) {
    $api = "https://huggingface.co/api/models/$($model.Repo)/revision/$($model.Revision)"
    $metadata = (Invoke-WebRequest -Uri $api -TimeoutSec 120).Content | ConvertFrom-Json
    $targetRoot = Join-Path $Root $model.Name
    New-Item -ItemType Directory -Force -Path $targetRoot | Out-Null
    $hashes = [ordered]@{}
    foreach ($sibling in $metadata.siblings) {
        $relative = [string]$sibling.rfilename
        if (Test-IgnoredFile $relative) { continue }
        $target = Join-Path $targetRoot ($relative -replace '/', '\')
        New-Item -ItemType Directory -Force -Path (Split-Path $target) | Out-Null
        $part = "$target.part"
        $uri = "https://huggingface.co/$($model.Repo)/resolve/$($model.Revision)/$($relative)?download=true"
        $downloaded = $false
        for ($attempt = 1; $attempt -le 5 -and -not $downloaded; $attempt++) {
            try {
                if (Test-Path $part) { Remove-Item -Force $part }
                Invoke-WebRequest -Uri $uri -OutFile $part -MaximumRedirection 10 -TimeoutSec 3600
                Move-Item -Force $part $target
                $downloaded = $true
            } catch {
                if ($attempt -eq 5) { throw }
                Start-Sleep -Seconds ([Math]::Min(16, [Math]::Pow(2, $attempt - 1)))
            }
        }
        $hashes[$relative] = (Get-FileHash -Algorithm SHA256 -LiteralPath $target).Hash.ToLowerInvariant()
        Write-Output ("{0}: {1}" -f $model.Name, $relative)
    }
    $record = [ordered]@{
        directory = (Resolve-Path $targetRoot).Path
        repository = $model.Repo
        revision = $model.Revision
        sha256 = $hashes
    }
    $record | ConvertTo-Json -Depth 8 | Set-Content -Encoding utf8 (Join-Path $targetRoot 'relay-record.json')
}
