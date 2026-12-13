[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)] [string] $AndroidJar,
    [Parameter(Mandatory = $true)] [string] $BuildTools,
    [Parameter(Mandatory = $true)] [string] $GradleLib,
    [Parameter(Mandatory = $true)] [string] $OutApk,
    [string] $ReleaseKey,
    [string] $Zig = 'zig',
    [string] $BuildDirectory = (Join-Path $PSScriptRoot '.build')
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

function Invoke-BuildTool {
    param([string] $Executable, [string[]] $Arguments)

    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "$(Split-Path -Leaf $Executable) exited with code $LASTEXITCODE."
    }
}

$androidLibrary = (Resolve-Path -LiteralPath $AndroidJar).ProviderPath
$xposedLibrary = Join-Path $PSScriptRoot 'libs/libxposed-api-102.0.0.jar'
$tools = (Resolve-Path -LiteralPath $BuildTools).ProviderPath
$output = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutApk)
$buildRoot = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($BuildDirectory)
$aapt = Join-Path $tools 'aapt2.exe'
$zipalign = Join-Path $tools 'zipalign.exe'
$d8 = Join-Path $tools 'lib/d8.jar'
$apksigner = Join-Path $tools 'lib/apksigner.jar'
$java = (Get-Command java.exe -CommandType Application).Source
$javac = (Get-Command javac.exe -CommandType Application).Source
$jar = (Get-Command jar.exe -CommandType Application).Source
$manifest = Join-Path $PSScriptRoot 'AndroidManifest.xml'
$resources = Join-Path $PSScriptRoot 'res'
$assets = Join-Path $PSScriptRoot 'assets'
$moduleEntry = Join-Path $PSScriptRoot 'META-INF/xposed/java_init.list'
$source = Join-Path $PSScriptRoot 'src'

foreach ($file in @($androidLibrary, $xposedLibrary, $aapt, $zipalign, $d8, $apksigner, $manifest, $moduleEntry)) {
    if (-not (Test-Path -LiteralPath $file -PathType Leaf)) {
        throw "Required file is missing: $file"
    }
}

[xml] $manifestXml = Get-Content -LiteralPath $manifest -Raw
$sdk = $manifestXml.SelectSingleNode('/manifest/uses-sdk')
$minApi = 0
if ($null -eq $sdk -or -not [int]::TryParse(
    $sdk.GetAttribute('minSdkVersion', 'http://schemas.android.com/apk/res/android'),
    [ref] $minApi
)) {
    throw 'AndroidManifest.xml must contain a numeric minSdkVersion.'
}

$stage = Join-Path $buildRoot ([guid]::NewGuid().ToString('N'))
$generated = Join-Path $stage 'generated'
$classes = Join-Path $stage 'classes'
$dex = Join-Path $stage 'dex'
$compiledResources = Join-Path $stage 'resources.zip'
$unsigned = Join-Path $stage 'unsigned.apk'
$aligned = Join-Path $stage 'aligned.apk'
$signed = Join-Path $stage 'signed.apk'
$classJar = Join-Path $stage 'classes.jar'
$keystore = Join-Path $buildRoot 'lumiaux-debug.p12'

[void] [System.IO.Directory]::CreateDirectory($generated)
[void] [System.IO.Directory]::CreateDirectory($classes)
[void] [System.IO.Directory]::CreateDirectory($dex)

try {
    $kotlin = & (Join-Path $PSScriptRoot 'build-kotlin.ps1') -SourceDirectory (Join-Path $PSScriptRoot 'renderer') `
        -OutputDirectory (Join-Path $stage 'kotlin') -GradleLib $GradleLib -AndroidJar $androidLibrary -JvmTarget 11
    Invoke-BuildTool $aapt @('compile', '--dir', $resources, '-o', $compiledResources)
    Invoke-BuildTool $aapt @(
        'link', '--manifest', $manifest, '-I', $androidLibrary,
        '-A', $assets, '--java', $generated, '-o', $unsigned, $compiledResources
    )

    $javaSources = @(Get-ChildItem -LiteralPath $source, $generated -Filter '*.java' -Recurse -File |
        Select-Object -ExpandProperty FullName)
    if ($javaSources.Count -eq 0) {
        throw 'No Java sources were found.'
    }

    $classPath = ($androidLibrary, $xposedLibrary, $kotlin.ClassesJar, $kotlin.RuntimeJar) -join [IO.Path]::PathSeparator
    Invoke-BuildTool $javac (@(
        '-encoding', 'UTF-8', '--release', '11', '-classpath', $classPath, '-d', $classes
    ) + $javaSources)
    Invoke-BuildTool $jar @('--create', '--no-manifest', '--file', $classJar, '-C', $classes, '.')
    Invoke-BuildTool $java @(
        '-cp', $d8, 'com.android.tools.r8.D8', '--release', '--min-api', "$minApi",
        '--lib', $androidLibrary, '--classpath', $xposedLibrary, '--output', $dex, $classJar,
        $kotlin.ClassesJar, $kotlin.RuntimeJar
    )

    $dexFiles = @(Get-ChildItem -LiteralPath $dex -Filter 'classes*.dex' -File)
    if ($dexFiles.Count -eq 0) {
        throw 'D8 did not produce classes.dex.'
    }

    foreach ($dexFile in $dexFiles) {
        Invoke-BuildTool $jar @('--update', '--file', $unsigned, '-C', $dex, $dexFile.Name)
    }
    Invoke-BuildTool $jar @('--update', '--file', $unsigned, '-C', $PSScriptRoot, 'META-INF/xposed')

    & (Join-Path $PSScriptRoot 'native/build.ps1') -Out $stage -Zig $Zig
    Invoke-BuildTool $jar @('--update', '--no-compress', '--file', $unsigned, '-C', $stage, 'lib/arm64-v8a/libcherryglass.so')
    Invoke-BuildTool $zipalign @('-f', '-P', '16', '4', $unsigned, $aligned)
    if ($ReleaseKey) {
        $keystore = (Resolve-Path -LiteralPath $ReleaseKey).ProviderPath
        if (-not $env:LUMIAUX_STORE_PASS) { throw 'Missing LUMIAUX_STORE_PASS' }
        $alias = 'lumiaux'
        $password = 'env:LUMIAUX_STORE_PASS'
    } else {
        $alias = 'lumiaux-debug'
        $password = 'pass:android'
    }
    if (-not $ReleaseKey -and -not (Test-Path -LiteralPath $keystore -PathType Leaf)) {
        $keytool = (Get-Command keytool.exe -CommandType Application).Source
        $stagedKey = Join-Path $stage 'new-debug.p12'
        Invoke-BuildTool $keytool @(
            '-genkeypair', '-keystore', $stagedKey, '-storetype', 'PKCS12',
            '-storepass', 'android', '-keypass', 'android', '-alias', 'lumiaux-debug',
            '-keyalg', 'RSA', '-keysize', '2048', '-validity', '10000',
            '-dname', 'CN=LumiaUX Debug, O=Android, C=US'
        )
        try {
            [System.IO.File]::Move($stagedKey, $keystore)
        } catch [System.IO.IOException] {
            if (-not (Test-Path -LiteralPath $keystore -PathType Leaf)) {
                throw
            }
        }
    }

    Invoke-BuildTool $java @(
        '-jar', $apksigner, 'sign', '--ks', $keystore, '--ks-type', 'PKCS12',
        '--ks-key-alias', $alias, '--ks-pass', $password,
        '--key-pass', $password, '--out', $signed, $aligned
    )
    Invoke-BuildTool $java @('-jar', $apksigner, 'verify', '--verbose', '--print-certs', $signed)
    Invoke-BuildTool $zipalign @('-c', '-P', '16', '4', $signed)

    [void] [System.IO.Directory]::CreateDirectory((Split-Path -Parent $output))
    Copy-Item -LiteralPath $signed -Destination $output -Force
    Get-FileHash -LiteralPath $output -Algorithm SHA256
} finally {
    $resolvedStage = (Resolve-Path -LiteralPath $stage).ProviderPath
    $resolvedBuildRoot = (Resolve-Path -LiteralPath $buildRoot).ProviderPath
    if ((Split-Path -Parent $resolvedStage) -eq $resolvedBuildRoot) {
        Remove-Item -LiteralPath $resolvedStage -Recurse -Force
    }
}
