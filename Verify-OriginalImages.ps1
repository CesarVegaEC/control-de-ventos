param(
 [string]$PngDirectory=(Join-Path $PSScriptRoot 'server\private\qr-originals'),
 [string]$CsvPath=(Join-Path $PSScriptRoot 'examples\manillas-originales.csv')
)
$ErrorActionPreference='Stop'
$jdk=Join-Path (Split-Path $PSScriptRoot -Parent) '.tools\jdk-17.0.17+10\bin'
$jar=Join-Path $PSScriptRoot 'tools\libs\zxing-core-3.5.4.jar'
$out=Join-Path $PSScriptRoot 'tests\runtime\image-verifier'
New-Item -ItemType Directory -Force $out | Out-Null
& (Join-Path $jdk 'javac.exe') -encoding UTF-8 -cp $jar -d $out (Join-Path $PSScriptRoot 'tools\VerifyOriginalImages.java')
if($LASTEXITCODE-ne 0){throw 'No se pudo compilar el verificador'}
& (Join-Path $jdk 'java.exe') "-Dfile.encoding=UTF-8" "-Dsun.stdout.encoding=UTF-8" -cp "$out;$jar" VerifyOriginalImages $PngDirectory $CsvPath (Join-Path $PSScriptRoot 'server\private\qr-originals') | Tee-Object -FilePath (Join-Path $PSScriptRoot 'docs\original-images-results.txt')
if($LASTEXITCODE-ne 0){throw 'Falló la verificación de PNG originales'}
