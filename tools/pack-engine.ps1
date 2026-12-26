# Pack a signed, launcher-free engine component for the in-app runtime.
param(
    [Parameter(Mandatory)][string]$Apk,
    [Parameter(Mandatory)][string]$OutputDirectory
)
$ErrorActionPreference = 'Stop'
$file = Get-Item -LiteralPath $Apk
if ($file.Name -notmatch '^MultiShell-(\d+\.\d+\.\d+)-((Chromium|Gecko)-[0-9.]+-(arm64-v8a|x86_64))\.apk$') {
    throw 'Expected a signed engine component, e.g. MultiShell-0.3.0-Gecko-162.0-arm64-v8a.apk'
}
$version = $Matches[1]
$label = $Matches[2]
$exe = if ($IsWindows) { 'aapt2.exe' } else { 'aapt2' }
$tool = Join-Path $env:ANDROID_HOME "build-tools/37.0.0/$exe"
$metadata = & $tool dump badging $file.FullName
if ($LASTEXITCODE -or $metadata[0] -notlike "package: name='app.multishell.browser.engine.*" -or
    $metadata[0] -notlike "*versionName='$version'*" -or ($metadata -match '^launchable-activity:')) {
    throw 'Only MultiShell engine components without a launcher activity can be distributed in the resource catalog.'
}
$digest = (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash.ToLowerInvariant()
$folder = New-Item -ItemType Directory -Path $OutputDirectory -Force
$target = Join-Path $folder.FullName "$label.zip"
# A stored first entry lets the Android client enforce the exact size while streaming.
$out = [System.IO.Compression.ZipFile]::Open($target, [System.IO.Compression.ZipArchiveMode]::Create)
try {
    [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($out, $file.FullName, 'engine.apk',
        [System.IO.Compression.CompressionLevel]::NoCompression) | Out-Null
    $info = $out.CreateEntry('component.json')
    $writer = [System.IO.StreamWriter]::new($info.Open())
    try {
        $writer.WriteLine((@{
            component = $label
            hostVersion = $version
            sha256 = $digest
        } | ConvertTo-Json))
    } finally { $writer.Dispose() }
} finally { $out.Dispose() }
Write-Host "$digest  $label.zip"
Get-Item -LiteralPath $target
