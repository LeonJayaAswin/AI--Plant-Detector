$ErrorActionPreference='Stop'
$sdk=$env:ANDROID_HOME
if (!$sdk) {$sdk='D:\Unity\6000.6.0f1\Editor\Data\PlaybackEngines\AndroidPlayer\SDK'}
$b="$sdk\build-tools\36.0.0"
$jar="$sdk\platforms\android-36\android.jar"
$env:JAVA_HOME=Split-Path (Split-Path (Get-Command javac).Source)
function Invoke-BuildStep($tool) {
    & $tool @args
    if ($LASTEXITCODE) {throw "$tool failed"}
}
New-Item -ItemType Directory -Force build/classes | Out-Null
Invoke-BuildStep "$b\aapt2.exe" compile --dir res -o build/res.zip
Invoke-BuildStep "$b\aapt2.exe" link -I $jar --manifest AndroidManifest.xml --min-sdk-version 28 --target-sdk-version 36 -A assets -0 onnx --version-code 7 --version-name 1.6 --java build -o build/base.apk build/res.zip
Invoke-BuildStep javac -encoding UTF-8 --release 11 -classpath "$jar;libs/*" -d build/classes build/garden/leaflens/R.java (Get-ChildItem src/*.java).FullName
Invoke-BuildStep jar cf build/classes.jar -C build/classes .
Invoke-BuildStep "$b\d8.bat" --lib $jar --min-api 28 --output build build/classes.jar libs/tensorflow-lite.jar libs/tensorflow-lite-api.jar libs/ort.jar
Invoke-BuildStep jar uf build/base.apk -C build classes.dex -C libs lib
Invoke-BuildStep "$b\zipalign.exe" -f 4 build/base.apk build/aligned.apk
if (!(Test-Path local.jks)) {
    Invoke-BuildStep keytool -genkeypair -alias debug -keystore local.jks -storepass android -keypass android -keyalg RSA -validity 10000 -dname CN=LeafLensDebug
}
Invoke-BuildStep "$b\apksigner.bat" sign --ks local.jks --ks-pass pass:android --out LeafLens.apk build/aligned.apk
Invoke-BuildStep "$b\apksigner.bat" verify --verbose LeafLens.apk
