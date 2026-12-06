$ErrorActionPreference = "Stop"

$sdk = "$env:LOCALAPPDATA\Android\Sdk"
$buildTools = "$sdk\build-tools\34.0.0"
$platformJar = "$sdk\platforms\android-35\android.jar"

$aapt2 = "$buildTools\aapt2.exe"
$d8 = "$buildTools\d8.bat"
$zipalign = "$buildTools\zipalign.exe"
$apksigner = "$buildTools\apksigner.bat"

$root = $PSScriptRoot
Push-Location $root
try {
$out = "build"
$resZip = "$out\res.zip"
$genJava = "$out\gen"
$classes = "$out\classes"
$dexOut = "$out\dex"
$unsignedApk = "$out\vezir-kible-unsigned.apk"
$alignedApk = "$out\vezir-kible-aligned.apk"
$signedApk = "$out\vezir-kible-v1.3.0.apk"

$keystoreDir = "$env:USERPROFILE\.vezir-kible"
$keystore = if ($env:VEZIR_KEYSTORE) { $env:VEZIR_KEYSTORE } else { "$keystoreDir\vezir-kible.keystore" }
if (!(Test-Path $keystoreDir)) { New-Item -ItemType Directory -Path $keystoreDir -Force | Out-Null }

if (Test-Path $out) { Remove-Item $out -Recurse -Force }
New-Item -ItemType Directory -Path $genJava, $classes, $dexOut | Out-Null

Write-Host "[1/5] Compiling resources with aapt2..."
& $aapt2 compile --dir "app\src\main\res" -o $resZip
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "[2/5] Linking resources and generating R.java..."
& $aapt2 link -o $unsignedApk `
    -I $platformJar `
    --manifest "app\src\main\AndroidManifest.xml" `
    --java $genJava `
    --min-sdk-version 8 `
    --target-sdk-version 35 `
    $resZip
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "[3/5] Compiling Java sources (Java 8 bytecode)..."
$javaFiles = @(Get-ChildItem "app\src\main\java" -Recurse -Filter *.java | ForEach-Object { $_.FullName })
$javaFiles += @(Get-ChildItem $genJava -Recurse -Filter *.java | ForEach-Object { $_.FullName })
& javac -source 8 -target 8 -encoding UTF-8 -Xlint:-options -bootclasspath $platformJar -d $classes $javaFiles
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "[4/5] Converting bytecode to DEX (min-api 8)..."
$classFiles = @(Get-ChildItem $classes -Recurse -Filter *.class | ForEach-Object { $_.FullName })
& $d8 --min-api 8 --lib $platformJar --output $dexOut $classFiles
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "[5/5] Packaging, aligning, and signing APK..."
& jar uf $unsignedApk -C $dexOut classes.dex
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

& $zipalign -f 4 $unsignedApk $alignedApk
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

if (!(Test-Path $keystore)) {
    $prevPref = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    & keytool -genkeypair -keystore $keystore -storepass android -alias vezirkible -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Vezir Kible,O=Vezir,C=TR" 2>$null
    $ErrorActionPreference = $prevPref
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

& $apksigner sign --ks $keystore --ks-pass pass:android --key-pass pass:android --ks-key-alias vezirkible --out $signedApk $alignedApk
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$sizeKb = [Math]::Round((Get-Item $signedApk).Length / 1024.0, 1)
Write-Host "BUILD SUCCESS: $signedApk ($sizeKb KB)"
} finally {
    Pop-Location
}
