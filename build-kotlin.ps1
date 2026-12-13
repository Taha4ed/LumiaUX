[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)] [string] $SourceDirectory,
    [Parameter(Mandatory = $true)] [string] $OutputDirectory,
    [Parameter(Mandatory = $true)] [string] $GradleLib,
    [Parameter(Mandatory = $true)] [string] $AndroidJar,
    [string[]] $AdditionalClasspath = @(),
    [ValidateSet('1.8', '11', '17')] [string] $JvmTarget = '17'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$source = (Resolve-Path -LiteralPath $SourceDirectory).ProviderPath
$gradleLibraries = (Resolve-Path -LiteralPath $GradleLib).ProviderPath
$androidLibrary = (Resolve-Path -LiteralPath $AndroidJar).ProviderPath
$destination = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputDirectory)
$java = (Get-Command java.exe -CommandType Application).Source

if (-not (Test-Path -LiteralPath $androidLibrary -PathType Leaf)) {
    throw 'AndroidJar must name the Android SDK android.jar file.'
}

$compiler = @(Get-ChildItem -LiteralPath $gradleLibraries -Filter 'kotlin-compiler-embeddable-*.jar' -File)
$stdlib = @(Get-ChildItem -LiteralPath $gradleLibraries -Filter 'kotlin-stdlib-*.jar' -File |
    Where-Object Name -Match '^kotlin-stdlib-\d')
$annotations = @(Get-ChildItem -LiteralPath $gradleLibraries -Filter 'annotations-*.jar' -File)
if ($compiler.Count -ne 1 -or $stdlib.Count -ne 1 -or $annotations.Count -ne 1) {
    throw 'GradleLib must point to an extracted Gradle distribution lib folder with its Kotlin compiler, stdlib, and annotations.'
}

$sources = @(Get-ChildItem -LiteralPath $source -Filter '*.kt' -Recurse -File |
    Sort-Object FullName | Select-Object -ExpandProperty FullName)
if ($sources.Count -eq 0) {
    throw "No Kotlin sources found in $source."
}

$targetLibraries = @($androidLibrary, $stdlib[0].FullName, $annotations[0].FullName)
foreach ($library in $AdditionalClasspath) {
    $targetLibraries += (Resolve-Path -LiteralPath $library).ProviderPath
}

[void] [System.IO.Directory]::CreateDirectory($destination)
$stagedJar = Join-Path $destination ('kotlin-classes-{0}.jar' -f [guid]::NewGuid().ToString('N'))
$classesJar = Join-Path $destination 'kotlin-classes.jar'
$runtimeJar = Join-Path $destination 'kotlin-stdlib.jar'
$compilerArgs = @(
    '-cp', (Join-Path $gradleLibraries '*'), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
    '-no-jdk', '-no-stdlib', '-no-reflect', '-jvm-target', $JvmTarget,
    '-module-name', 'cherrypick_renderer', '-classpath', ($targetLibraries -join [IO.Path]::PathSeparator),
    '-d', $stagedJar
) + $sources

try {
    & $java @compilerArgs
    if ($LASTEXITCODE -ne 0) {
        throw "Kotlin compilation failed with exit code $LASTEXITCODE."
    }

    Copy-Item -LiteralPath $stdlib[0].FullName -Destination $runtimeJar -Force
    Move-Item -LiteralPath $stagedJar -Destination $classesJar -Force
    [pscustomobject] @{ ClassesJar = $classesJar; RuntimeJar = $runtimeJar }
} finally {
    if (Test-Path -LiteralPath $stagedJar -PathType Leaf) {
        Remove-Item -LiteralPath $stagedJar -Force
    }
}
