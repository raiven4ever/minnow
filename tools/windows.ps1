param(
    [string] $Version = "0.7.0",
    [string] $Jdk = $env:JAVA_HOME,
    [switch] $Prepared
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
if ($Version -notmatch '^\d+\.\d+\.\d+$') { throw 'Use a three-part version' }
$build = Join-Path $root 'desktop/build'
$cache = Join-Path $build 'engines'
$output = Join-Path $build "release-$Version"
$inputDir = Join-Path $build 'install/Minnow/lib'
New-Item -ItemType Directory -Force -Path $cache, $output | Out-Null

function Get-MinnowAsset([string] $Name, [string] $Url, [string] $Hash) {
    $path = Join-Path $cache $Name
    if (!(Test-Path $path) -or (Get-FileHash $path).Hash -ne $Hash) {
        curl.exe -fsSL --retry 3 $Url -o $path
        if ($LASTEXITCODE -or (Get-FileHash $path).Hash -ne $Hash) { throw "Failed verification of $Name" }
    }
    return $path
}

$fish = Get-MinnowAsset 'stockfish.zip' 'https://github.com/official-stockfish/Stockfish/releases/download/sf_19/stockfish-windows-x86-64-universal.zip' '3c8bf1f9ea66a09350a40df4f632288285ac206d99f33ab5842c408fc30b48a7'
$patricia = Get-MinnowAsset 'patricia.exe' 'https://github.com/Adam-Kulju/Patricia/releases/download/5.1/patricia_v2.exe' '5b3e90932771c218babf2c12ea55af8389f7bef1e5fc6c391d9415f86b4fff51'
if (!$Prepared) {
    & .\desktop\gradlew.bat -p desktop test installDist
    if ($LASTEXITCODE) { throw 'Desktop build failed' }
}
$assets = Join-Path $inputDir 'engines'
New-Item -ItemType Directory -Force -Path $assets | Out-Null
tar.exe -xf $fish -C $cache 'stockfish/stockfish-windows-x86-64-universal.exe'
if ($LASTEXITCODE) { throw 'Cannot unpack Stockfish' }
Copy-Item "$cache/stockfish/stockfish-windows-x86-64-universal.exe" "$assets/stockfish.exe"
Copy-Item $patricia "$assets/patricia.exe"
$model = Join-Path $cache 'maia3_5m.onnx'
if (!(Test-Path $model)) {
    curl.exe -fsSL --retry 3 'https://registry.npmjs.org/maia3-js/-/maia3-js-0.2.0.tgz' -o "$cache/maia.tgz"
    if ($LASTEXITCODE) { throw 'Cannot fetch Maia' }
    tar.exe -xf "$cache/maia.tgz" -C $cache --strip-components 2 'package/models/maia3_5m.onnx'
    if ($LASTEXITCODE) { throw 'Cannot unpack Maia' }
}
if ((Get-FileHash $model).Hash -ne 'f7bd01b3e41dceb5e93eb9f4c61e9c4db8b35411effd1d8c984b006cd74bb804') { throw 'Bad Maia checksum' }
Copy-Item $model $assets
Copy-Item 'desktop/src/main/resources/*.txt' $assets
$image = Join-Path $build ("package-" + [guid]::NewGuid())
$runtime = Join-Path $image 'Minnow/runtime'
New-Item -ItemType Directory -Path "$image/Minnow/app" -Force | Out-Null
Copy-Item "$inputDir/*.jar" "$image/Minnow/app"
Copy-Item $assets "$image/Minnow/app" -Recurse
& "$Jdk/bin/jlink.exe" --output $runtime --strip-debug --no-man-pages --no-header-files `
    --add-modules 'java.se,jdk.crypto.ec,jdk.unsupported,jdk.zipfs,jdk.charsets,jdk.localedata,jdk.accessibility'
if ($LASTEXITCODE) { throw 'Could not bundle runtime' }
$final = "Minnow-$Version-windows-x64.msi"
py -3 tools/windows_msi.py $image $Version "$output/$final"
if ($LASTEXITCODE) { throw 'MSI packaging failed' }
& "$PSScriptRoot/check_windows.ps1" -Msi "$output/$final" -Image "$image/Minnow" -Version $Version
$sha = (Get-FileHash "$output/$final" -Algorithm SHA256).Hash.ToLowerInvariant()
[IO.File]::WriteAllText("$output/$final.sha256", "$sha  $final`n", [Text.Encoding]::ASCII)
Write-Output "$sha  $final"
