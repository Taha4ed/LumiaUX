param([string]$Out,[string]$Zig)
$ErrorActionPreference='Stop'
$abi=Join-Path $Out "lib/arm64-v8a"
New-Item -ItemType Directory -Path $abi -Force | Out-Null
$common=@('cc','-target','aarch64-linux-android','-shared','-nostdlib','-fPIC','-O2','-fno-stack-protector','-Wl,-z,max-page-size=16384')
foreach($name in 'c','log'){
    & $Zig @common "-Wl,-soname,lib$name.so" "-D$($name.ToUpper())_STUB" "$PSScriptRoot/linkonly.c" -o "$Out/lib$name.so"
    if ($LASTEXITCODE) {throw "Stub build failed"}
}
& $Zig @common '-Wl,-soname,libcherryglass.so' '-Wl,-z,defs' "$PSScriptRoot/launcher.c" "$Out/libc.so" "$Out/liblog.so" -o "$abi/libcherryglass.so"
if ($LASTEXITCODE) {throw "Native build failed"}
