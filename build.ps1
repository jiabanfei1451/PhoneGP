$ErrorActionPreference = 'Stop'

# PhoneGP Android 打包脚本（从零重建）
# 依赖：Android SDK build-tools 36.1.0 + platform android-36.1 + JDK（Android Studio 自带）

$root = $PSScriptRoot
$Sdk  = 'D:\Tool\AndroidSDK\SDK'
$bt   = Join-Path $Sdk 'build-tools\36.1.0'
$androidJar = Join-Path $Sdk 'platforms\android-36.1\android.jar'
$Jdk  = 'D:\Tool\Android Sutdio\jbr'
$env:JAVA_HOME = $Jdk

$javac   = Join-Path $Jdk 'bin\javac.exe'
$jar     = Join-Path $Jdk 'bin\jar.exe'
$aapt2   = Join-Path $bt 'aapt2.exe'
$d8      = Join-Path $bt 'd8.bat'
$zipalign= Join-Path $bt 'zipalign.exe'
$apksigner = Join-Path $bt 'apksigner.bat'

$build = Join-Path $root 'build'
if (Test-Path $build) { Remove-Item $build -Recurse -Force }
New-Item -ItemType Directory -Path $build | Out-Null
New-Item -ItemType Directory -Path (Join-Path $build 'gen') | Out-Null
New-Item -ItemType Directory -Path (Join-Path $build 'classes') | Out-Null
New-Item -ItemType Directory -Path (Join-Path $build 'dex') | Out-Null

Write-Host "SDK     : $Sdk"
Write-Host "android : $androidJar"
Write-Host "javac   : $javac"

Write-Host "[1/6] aapt2 compile"
& $aapt2 compile --dir (Join-Path $root 'res') -o (Join-Path $build 'res.zip')
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

Write-Host "[2/6] aapt2 link"
& $aapt2 link -o (Join-Path $build 'base.apk') -I $androidJar `
    --manifest (Join-Path $root 'AndroidManifest.xml') `
    --java (Join-Path $build 'gen') `
    --min-sdk-version 31 --target-sdk-version 36 `
    --version-code 3 --version-name "2.1" `
    (Join-Path $build 'res.zip')
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Host "[3/6] javac"
$srcs = @()
$srcs += Get-ChildItem (Join-Path $root 'src') -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$srcs += Get-ChildItem (Join-Path $build 'gen') -Recurse -Filter *.java | ForEach-Object { $_.FullName }
& $javac -encoding UTF-8 -source 8 -target 8 -nowarn -classpath $androidJar -d (Join-Path $build 'classes') @srcs 2>&1 | Where-Object { $_ -notmatch "bootstrap class path|source value 8|target value 8|deprecat" }
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host "[4/6] d8"
$classesJar = Join-Path $build 'classes.jar'
& $jar cf $classesJar -C (Join-Path $build 'classes') .
& $d8 --lib $androidJar --min-api 31 --output (Join-Path $build 'dex') $classesJar
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Write-Host "[5/6] 打包 dex"
$unsigned = Join-Path $build 'unsigned.apk'
Copy-Item (Join-Path $build 'base.apk') $unsigned -Force
& $jar uf $unsigned -C (Join-Path $build 'dex') classes.dex
if ($LASTEXITCODE -ne 0) { throw "dex 打包失败" }

Write-Host "[6/6] zipalign + apksigner"
$aligned = Join-Path $build 'aligned.apk'
& $zipalign -f 4 $unsigned $aligned
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

$out = Join-Path $root '..\apk\PhoneGP.apk'
New-Item -ItemType Directory -Path (Split-Path $out) -Force | Out-Null
& $apksigner sign --ks (Join-Path $root 'phonegp.jks') --ks-pass pass:phonegp --key-pass pass:phonegp `
    --ks-key-alias phonegp --out $out $aligned
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }

$kb = [math]::Round((Get-Item $out).Length / 1KB, 1)
Write-Host "OK $out  $kb KB"
