param(
    [ValidateSet("apk", "aab", "both")]
    [string]$Format = "both",
    [switch]$Release
)

$ErrorActionPreference = "Stop"

$sdk = "$env:LOCALAPPDATA\Android\Sdk"
$buildTools = "$sdk\build-tools\35.0.0"
if (!(Test-Path $buildTools)) { $buildTools = "$sdk\build-tools\34.0.0" }
$platformJar = "$sdk\platforms\android-36\android.jar"

$aapt2 = "$buildTools\aapt2.exe"
$d8 = "$buildTools\d8.bat"
$zipalign = "$buildTools\zipalign.exe"
$apksigner = "$buildTools\apksigner.bat"

$root = $PSScriptRoot
Push-Location $root
try {
    [xml]$manifestXml = Get-Content "app\src\main\AndroidManifest.xml" -Encoding UTF8
    $versionName = $manifestXml.manifest.GetAttribute("versionName", "http://schemas.android.com/apk/res/android")
    if (-not $versionName) { $versionName = "1.0.0" }
    $targetSdk = $manifestXml.manifest.'uses-sdk'.GetAttribute("targetSdkVersion", "http://schemas.android.com/apk/res/android")
    if (-not $targetSdk) { $targetSdk = "36" }
    $minSdk = $manifestXml.manifest.'uses-sdk'.GetAttribute("minSdkVersion", "http://schemas.android.com/apk/res/android")
    if (-not $minSdk) { $minSdk = "8" }

    $out = "build"
    $resZip = "$out\res.zip"
    $genJava = "$out\gen"
    $classes = "$out\classes"
    $dexOut = "$out\dex"
    $unsignedApk = "$out\vezir-kible-unsigned.apk"
    $alignedApk = "$out\vezir-kible-aligned.apk"
    $signedApk = "$out\vezir-kible-v$versionName.apk"
    $baseResZip = "$out\base-res.zip"
    $baseStage = "$out\base-stage"
    $baseZip = "$out\base.zip"
    $unsignedAab = "$out\vezir-kible-unsigned.aab"
    $signedAab = "$out\vezir-kible-v$versionName.aab"

    $keystoreDir = "$env:USERPROFILE\.vezir-kible"
    $bundletoolJar = if ($env:BUNDLETOOL_JAR) { $env:BUNDLETOOL_JAR } else { "$keystoreDir\bundletool.jar" }
    if (!(Test-Path $keystoreDir)) { New-Item -ItemType Directory -Path $keystoreDir -Force | Out-Null }

    $keystore = $env:VEZIR_KEYSTORE
    $storePass = $env:VEZIR_STORE_PASS
    $keyAlias = $env:VEZIR_KEY_ALIAS
    $keyPass = $env:VEZIR_KEY_PASS

    if ($Release -and -not $keystore) {
        $credFile = "$keystoreDir\upload-keystore-credentials.txt"
        if (Test-Path $credFile) {
            $creds = @{}
            Get-Content $credFile | ForEach-Object {
                if ($_ -match '^([^=]+)=(.*)$') { $creds[$matches[1].Trim()] = $matches[2].Trim() }
            }
            $keystore = $creds["KEYSTORE_PATH"]
            $keyAlias = $creds["KEY_ALIAS"]
            $storePass = $creds["STORE_PASS"]
            $keyPass = $creds["KEY_PASS"]
        } else {
            throw "Release mode requested but upload-keystore-credentials.txt and VEZIR_KEYSTORE were not found."
        }
    }

    if (-not $keystore) { $keystore = "$keystoreDir\vezir-kible.keystore" }
    if (-not $storePass) { $storePass = "android" }
    if (-not $keyAlias) { $keyAlias = "vezirkible" }
    if (-not $keyPass) { $keyPass = $storePass }

    if (!(Test-Path $keystore)) {
        $prevPref = $ErrorActionPreference
        $ErrorActionPreference = "Continue"
        & keytool -genkeypair -keystore $keystore -storepass $storePass -alias $keyAlias -keypass $keyPass -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Vezir Kible,O=Vezir,C=TR" 2>$null
        $ec = $LASTEXITCODE
        $ErrorActionPreference = $prevPref
        if ($ec -ne 0) { exit $ec }
    }

    if (Test-Path $out) { Remove-Item $out -Recurse -Force }
    New-Item -ItemType Directory -Path $genJava, $classes, $dexOut | Out-Null

    Write-Host "[1/6] Compiling resources with aapt2 (targetSdk=$targetSdk)..."
    & $aapt2 compile --dir "app\src\main\res" -o $resZip
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    $buildApk = ($Format -eq "apk" -or $Format -eq "both")
    $buildAab = ($Format -eq "aab" -or $Format -eq "both")

    Write-Host "[2/6] Linking resources and generating R.java..."
    if ($buildApk) {
        & $aapt2 link -o $unsignedApk `
            -I $platformJar `
            --manifest "app\src\main\AndroidManifest.xml" `
            --java $genJava `
            --min-sdk-version $minSdk `
            --target-sdk-version $targetSdk `
            $resZip
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }

    if ($buildAab) {
        & $aapt2 link --proto-format -o $baseResZip `
            -I $platformJar `
            --manifest "app\src\main\AndroidManifest.xml" `
            --java $genJava `
            --min-sdk-version $minSdk `
            --target-sdk-version $targetSdk `
            $resZip
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }

    Write-Host "[3/6] Compiling Java sources (Java 8 bytecode)..."
    $javaFiles = @(Get-ChildItem "app\src\main\java" -Recurse -Filter *.java | ForEach-Object { $_.FullName })
    $javaFiles += @(Get-ChildItem $genJava -Recurse -Filter *.java | ForEach-Object { $_.FullName })
    & javac -source 8 -target 8 -encoding UTF-8 -Xlint:-options -bootclasspath $platformJar -d $classes $javaFiles
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    Write-Host "[4/6] Converting bytecode to DEX (min-api $minSdk)..."
    $classFiles = @(Get-ChildItem $classes -Recurse -Filter *.class | ForEach-Object { $_.FullName })
    & $d8 --min-api $minSdk --lib $platformJar --output $dexOut $classFiles
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    if ($buildApk) {
        Write-Host "[5/6] Packaging, aligning, and signing APK..."
        & jar uf $unsignedApk -C $dexOut classes.dex
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

        & $zipalign -f 4 $unsignedApk $alignedApk
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

        & $apksigner sign --ks $keystore --ks-pass "pass:$storePass" --key-pass "pass:$keyPass" --ks-key-alias $keyAlias --out $signedApk $alignedApk
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

        $apkKb = [Math]::Round((Get-Item $signedApk).Length / 1024.0, 1)
        Write-Host "APK SUCCESS: $signedApk ($apkKb KB)"
    }

    if ($buildAab) {
        if (!(Test-Path $bundletoolJar)) {
            throw "bundletool.jar not found at $bundletoolJar"
        }
        Write-Host "[6/6] Packaging, signing, and validating AAB..."
        New-Item -ItemType Directory -Path $baseStage, "$baseStage\manifest", "$baseStage\dex" | Out-Null
        $absBaseRes = (Resolve-Path $baseResZip).Path
        Push-Location $baseStage
        try {
            & jar xf $absBaseRes
            if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        } finally {
            Pop-Location
        }
        Move-Item "$baseStage\AndroidManifest.xml" "$baseStage\manifest\AndroidManifest.xml" -Force
        Copy-Item "$dexOut\classes.dex" "$baseStage\dex\classes.dex" -Force

        & jar cfM $baseZip -C $baseStage .
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

        & java -jar $bundletoolJar build-bundle --modules=$baseZip --output=$unsignedAab
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

        $prevPref = $ErrorActionPreference
        $ErrorActionPreference = "Continue"
        & jarsigner -sigalg SHA256withRSA -digestalg SHA-256 -keystore $keystore -storepass $storePass -keypass $keyPass -signedjar $signedAab $unsignedAab $keyAlias 2>$null
        $ec = $LASTEXITCODE
        $ErrorActionPreference = $prevPref
        if ($ec -ne 0) { exit $ec }

        & java -jar $bundletoolJar validate --bundle=$signedAab
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

        $aabKb = [Math]::Round((Get-Item $signedAab).Length / 1024.0, 1)
        Write-Host "AAB SUCCESS: $signedAab ($aabKb KB)"
    }
} finally {
    Pop-Location
}
