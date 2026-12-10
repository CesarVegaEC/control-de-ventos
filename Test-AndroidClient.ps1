param()
$ErrorActionPreference='Stop'
$platformRoot=$PSScriptRoot
$workspaceRoot=Split-Path -Parent $platformRoot
$jdk=Join-Path $workspaceRoot '.tools\jdk-17.0.17+10\bin'
$javaRoot=Join-Path $platformRoot 'android\app\src\main\java\com\umbral\event'
$out=Join-Path $platformRoot 'tests\runtime\client-classes'
New-Item -ItemType Directory -Force $out | Out-Null
& (Join-Path $jdk 'javac.exe') -encoding UTF-8 -d $out (Join-Path $javaRoot 'ScanFlow.java') (Join-Path $javaRoot 'SessionPolicy.java') (Join-Path $javaRoot 'OriginalImageProof.java') (Join-Path $javaRoot 'QrDebounce.java') (Join-Path $platformRoot 'tests\android\ClientChecks.java')
if($LASTEXITCODE-ne 0){throw 'Falló compilación de comprobaciones'}
& (Join-Path $jdk 'java.exe') "-Dfile.encoding=UTF-8" "-Dsun.stdout.encoding=UTF-8" -cp $out com.umbral.event.ClientChecks $platformRoot | Tee-Object -FilePath (Join-Path $platformRoot 'docs\android-client-results.txt')
if($LASTEXITCODE-ne 0){throw 'Fallaron comprobaciones cliente'}


