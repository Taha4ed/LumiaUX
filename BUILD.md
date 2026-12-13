# Build LumiaUX

Use Windows, PowerShell 7, JDK 17 or newer, Android SDK platform 35, Build Tools 35.0.0, a Gradle 8.10.2 distribution and Zig 0.13.0. Put Java tools and Zig on PATH. The script uses the Kotlin compiler bundled with Gradle and the included libxposed API 102 compile-time JAR.

From the repository root, adapt the SDK and Gradle paths.

~~~powershell
$sdk = $env:ANDROID_HOME
$params = @{
    AndroidJar = "$sdk\platforms\android-35\android.jar"
    BuildTools = "$sdk\build-tools\35.0.0"
    GradleLib = "C:\gradle-8.10.2\lib"
    Zig = "zig"
    OutApk = "./outputs/LumiaUX-local.apk"
}
./build.ps1 @params
~~~

Local builds create a **debug** key under .build. For a release pass -ReleaseKey with the path to your private PKCS12 keystore containing alias lumiaux and provide its password in LUMIAUX_STORE_PASS. Keep signing material outside the checkout. The build verifies alignment and prints APK and certificate fingerprints. Only the ARM64 library is shipped. native/linkonly.c provides temporary linker stubs. Android supplies the real libraries at runtime.

## Renderer checks

Run the following after defining the build parameters above.

~~~powershell
$lib = $params.GradleLib
$stdlib = "$lib\kotlin-stdlib-1.9.24.jar"
New-Item -ItemType Directory -Force outputs | Out-Null
java -cp "$lib/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath $stdlib -d outputs/check.jar tests/Crystal.kt tests/DepthCheck.kt renderer/src/com/cosmod/launcherglass/hyperos/GlassLens.kt
foreach ($test in 'CrystalKt','DepthCheckKt') {
    java -cp "outputs/check.jar;$stdlib" "com.cosmod.launcherglass.hyperos.$test"
}
~~~
