param([switch]$AllowUnconfigured,[switch]$EmulatorCheck)
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$unity='D:\Unity\6000.6.0f1\Editor\Data\PlaybackEngines\AndroidPlayer'
if (!$env:ANDROID_HOME) {$env:ANDROID_HOME="$unity\SDK"}
$env:JAVA_HOME=Split-Path (Split-Path (Get-Command javac).Source)
$env:GRADLE_USER_HOME="$pwd\build\gradle-cache"
$env:ANDROID_USER_HOME="$pwd\build\android-home"
if(Test-Path google-services.json){
    $config=Get-Content -Raw google-services.json | ConvertFrom-Json
    if('leaf.lens' -notin $config.client.client_info.android_client_info.package_name -and 'garden.leaflens' -notin $config.client.client_info.android_client_info.package_name){throw "Register garden.leaflens in Firebase and download its Android configuration."}
}elseif(!$AllowUnconfigured){throw "Missing google-services.json. Use -AllowUnconfigured only for local tests."}
if(!(Test-Path local.jks)){
    keytool -genkeypair -alias debug -keystore local.jks -storepass android -keypass android -keyalg RSA -validity 10000 -dname CN=LeafLensDebug
    if($LASTEXITCODE){throw 'Signing key generation failed'}
}
$launcher="$unity\Tools\gradle\lib\gradle-launcher-9.1.0.jar"
$checkFlag="-PemulatorCheck=$($EmulatorCheck.IsPresent.ToString().ToLowerInvariant())"
if(Test-Path $launcher){java -classpath $launcher org.gradle.launcher.GradleMain assembleDebug $checkFlag --console plain}
else{gradle assembleDebug $checkFlag --console plain}
if($LASTEXITCODE){throw 'Gradle failed'}
$apk=(Get-ChildItem build/outputs/apk/debug/*.apk | Select-Object -First 1).FullName
& "$env:ANDROID_HOME\build-tools\36.0.0\apksigner.bat" verify $apk
if($LASTEXITCODE){throw 'APK verification failed'}
if($EmulatorCheck){Write-Host "Emulator only. Do not distribute $apk"}
elseif(Test-Path google-services.json){Copy-Item $apk LeafLens.apk -Force}
else{Copy-Item $apk build/LeafLens-local.apk -Force}
