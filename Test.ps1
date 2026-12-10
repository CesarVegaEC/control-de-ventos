param()
$ErrorActionPreference='Stop'
$platformRoot=$PSScriptRoot
$mysql=Join-Path $platformRoot '.tools\mysql-8.4.13.1-winx64\bin\mysqld.exe'
$admin=Join-Path $platformRoot '.tools\mysql-8.4.13.1-winx64\bin\mysqladmin.exe'
$data=Join-Path $platformRoot 'tests\runtime\mysql'
$port=33318
$env:PHP_BIN=Join-Path $platformRoot '.tools\php-runtime\php.exe'
$env:PHP_EXT=Join-Path $platformRoot '.tools\php-runtime\ext'
$env:MANILLAS_TEST_PORT="$port"
if(-not(Test-Path -LiteralPath $mysql)){throw 'Se requiere MySQL portátil en .tools; alternativamente ejecutar la suite con un motor temporal propio.'}
$client=[Net.Sockets.TcpClient]::new()
try{$open=$client.ConnectAsync('127.0.0.1',$port).Wait(500)}catch{$open=$false}finally{$client.Dispose()}
if($open){throw "Puerto $port ocupado. No se ejecutarán pruebas contra un motor no iniciado por este script."}
New-Item -ItemType Directory -Force (Split-Path $data -Parent) | Out-Null
$basedir=Split-Path (Split-Path $mysql -Parent) -Parent
if(-not(Test-Path -LiteralPath $data)){
 & $mysql --no-defaults --initialize-insecure "--basedir=$basedir" "--datadir=$data" --console
 if($LASTEXITCODE-ne 0){throw 'Falló inicialización de la instancia temporal'}
}
$arguments=@('--no-defaults',("--basedir="+[char]34+$basedir+[char]34),("--datadir="+[char]34+$data+[char]34),'--bind-address=127.0.0.1',"--port=$port",'--mysqlx=0','--console')
$process=Start-Process -FilePath $mysql -ArgumentList $arguments -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $platformRoot 'tests\runtime\mysql-stdout.log') -RedirectStandardError (Join-Path $platformRoot 'tests\runtime\mysql-stderr.log')
try{
 $ready=$false
 for($i=0;$i-lt 40;$i++){
  if($process.HasExited){throw 'MySQL no inició. Ver tests/runtime/mysql-stderr.log'}
  $client=[Net.Sockets.TcpClient]::new()
  try{$ready=$client.ConnectAsync('127.0.0.1',$port).Wait(200)}catch{$ready=$false}finally{$client.Dispose()}
  if($ready){break};Start-Sleep -Milliseconds 250
 }
 if(-not $ready){throw 'MySQL no disponible'}
 node (Join-Path $platformRoot 'tests\integration.mjs')
 if($LASTEXITCODE-ne 0){throw 'Falló la suite de integración'}
}finally{
 & $admin --no-defaults --host=127.0.0.1 "--port=$port" --user=root shutdown
 if(-not $process.WaitForExit(10000)){Stop-Process -Id $process.Id}
}
