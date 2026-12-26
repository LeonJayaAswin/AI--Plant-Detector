$ErrorActionPreference='Stop'
$sdk='D:\Unity\6000.6.0f1\Editor\Data\PlaybackEngines\AndroidPlayer\SDK'
$b="$sdk\build-tools\36.0.0"
$jar="$sdk\platforms\android-36\android.jar"
$env:JAVA_HOME=Split-Path (Split-Path (Get-Command javac).Source)
New-Item -Force -ItemType Directory build/check/classes,build/check/assets | Out-Null

& "$b\aapt2.exe" link -I $jar --manifest tests/AndroidManifest.xml --min-sdk-version 28 --target-sdk-version 36 -A build/qa/photos -o build/check/base.apk
javac -encoding UTF-8 --release 11 -classpath "$jar;build/classes;libs/*" -d build/check/classes tests/Check.java
jar cf build/check/test.jar -C build/check/classes .
& "$b\d8.bat" --lib $jar --classpath build/classes.jar --min-api 28 --output build/check build/check/test.jar
jar uf build/check/base.apk -C build/check classes.dex
& "$b\zipalign.exe" -f 4 build/check/base.apk build/check/app.apk
& "$b\apksigner.bat" sign --ks local.jks --ks-pass pass:android build/check/app.apk

