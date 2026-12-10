param([switch]$Offline)
$ErrorActionPreference='Stop'
$platformRoot=$PSScriptRoot
$workspaceRoot=Split-Path -Parent $platformRoot
$env:JAVA_HOME=Join-Path $workspaceRoot '.tools\jdk-17.0.17+10'
$env:ANDROID_HOME=Join-Path $workspaceRoot '.tools\android-sdk'
$env:GRADLE_USER_HOME=Join-Path $workspaceRoot '.tools\gradle-cache'
$env:ANDROID_USER_HOME=Join-Path $workspaceRoot '.tools\android-user'
$gradle=Join-Path $workspaceRoot '.tools\gradle-8.9\bin\gradle.bat'
if(-not(Test-Path -LiteralPath $gradle)){$gradle=Join-Path $platformRoot 'android\gradlew.bat'}
Push-Location (Join-Path $platformRoot 'android')
try{
 $buildArgs=@("--no-daemon","--console=plain","assembleDebug","lintDebug")
 if($Offline){$buildArgs+= '--offline'}
 & $gradle "-Duser.home=$(Join-Path $workspaceRoot '.tools\user-home')" @buildArgs
 if($LASTEXITCODE-ne 0){throw 'Falló compilación o lint'}
 Copy-Item -LiteralPath app\build\outputs\apk\debug\app-debug.apk -Destination (Join-Path $platformRoot 'dist\Umbral-pruebas.apk') -Force
}finally{Pop-Location}
