param()
$ErrorActionPreference='Stop'
$platformRoot=$PSScriptRoot
$target=Join-Path $platformRoot 'dist\Umbral-entrega.zip'
Add-Type -AssemblyName System.IO.Compression
$stream=[IO.File]::Open($target,[IO.FileMode]::Create)
$archive=[IO.Compression.ZipArchive]::new($stream,[IO.Compression.ZipArchiveMode]::Create)
try{
 $sources=@('android','server','docs','examples','tests','tools')
 foreach($source in $sources){
  Get-ChildItem -LiteralPath (Join-Path $platformRoot $source) -Recurse -File -Force | ForEach-Object {
   $relative=[IO.Path]::GetRelativePath($platformRoot,$_.FullName).Replace('\','/')
   if($relative -notmatch '^android/(app/build/|\.gradle/|local\.properties$)' -and $relative -notmatch '^tests/runtime/' -and $relative -ne 'server/config.php'){
    [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive,$_.FullName,$relative,[IO.Compression.CompressionLevel]::Optimal) | Out-Null
   }
  }
 }
 foreach($name in @('README.md','.gitignore','Build.ps1','Test.ps1','Test-AndroidClient.ps1','Verify-OriginalImages.ps1','Package.ps1','dist/Umbral-pruebas.apk','dist/compatibilidad-apk.json','dist/apk-signature.txt','dist/lint-results-debug.html','dist/lint-results-debug.txt')){
  [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive,(Join-Path $platformRoot $name),$name,[IO.Compression.CompressionLevel]::Optimal) | Out-Null
 }
}finally{$archive.Dispose();$stream.Dispose()}
$checks=@('dist/Umbral-pruebas.apk','dist/Umbral-entrega.zip','examples/manillas-1000.csv','server/migrations/001_initial.sql','server/private/qr-originals/manifest.json') | ForEach-Object {
 ((Get-FileHash -LiteralPath (Join-Path $platformRoot $_) -Algorithm SHA256).Hash.ToLower())+'  '+$_
}
$checks | Set-Content -Encoding utf8 (Join-Path $platformRoot 'dist\SHA256SUMS.txt')
Write-Host "Paquete: $target"
