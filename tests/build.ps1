$ErrorActionPreference='Stop'
$sdk='D:\Unity\6000.6.0f1\Editor\Data\PlaybackEngines\AndroidPlayer\SDK'
$b="$sdk\build-tools\36.0.0"
$jar="$sdk\platforms\android-36\android.jar"
$env:JAVA_HOME=Split-Path (Split-Path (Get-Command javac).Source)
New-Item -Force -ItemType Directory build/check/classes,build/check/assets | Out-Null

$id=(Get-Content build/outputs/apk/debug/output-metadata.json -Raw | ConvertFrom-Json).applicationId
if($id -notin 'garden.leaflens','leaf.lens'){throw "Unknown app id"}
(Get-Content tests/AndroidManifest.xml -Raw).Replace('targetPackage="garden.leaflens"', 'targetPackage="'+$id+'"') | Set-Content build/check/AndroidManifest.xml
& "$b\aapt2.exe"  link -I $jar --manifest build/check/AndroidManifest.xml --min-sdk-version 28 --target-sdk-version 36 -A build/qa/photos -o build/check/base.apk
$classes=(Get-ChildItem build/intermediates/javac -Recurse -Filter Main.class | Where-Object FullName -like '*garden\leaflens\Main.class' | Select-Object -First 1).Directory.Parent.Parent.FullName
if(!$classes){throw "Build the app first"}
javac -encoding UTF-8 --release 11 -classpath "$jar;$classes;libs/*" -d build/check/classes tests/Check.java
if($LASTEXITCODE){throw "Test compilation failed"}
jar cf build/check/test.jar -C build/check/classes .
& "$b\d8.bat" --lib $jar --classpath $classes --min-api 28 --output build/check build/check/test.jar
jar uf build/check/base.apk -C build/check classes.dex
& "$b\zipalign.exe" -f 4 build/check/base.apk build/check/app.apk
& "$b\apksigner.bat" sign --ks local.jks --ks-pass pass:android build/check/app.apk

