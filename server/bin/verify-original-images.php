<?php
declare(strict_types=1);
if(PHP_SAPI!=='cli'){http_response_code(404);exit;}
require dirname(__DIR__).'/src/Core.php';
$config=require (getenv('MANILLAS_CONFIG')?:dirname(__DIR__).'/config.php');
$db=connectDb($config);
$images=new OriginalImages($config['original_qr_directory']??dirname(__DIR__).'/private/qr-originals');
$rows=query($db,'SELECT number,qr FROM wristbands ORDER BY number')->fetchAll();
$failed=0;
foreach($rows as $row){
    try{$images->load($row['number'],$row['qr']);}
    catch(ApiError $e){fwrite(STDERR,'No coincide o falta imagen: '.$row['number'].PHP_EOL);$failed++;}
}
if(!$rows){fwrite(STDERR,"No hay manillas en la base; importar el lote correcto antes de verificar.\n");exit(1);}
if($failed){fwrite(STDERR,"Verificación fallida: $failed de ".count($rows).". No se modificó la base.\n");exit(1);}
echo "OK: ".count($rows)." imágenes privadas coinciden con sus QR en la base (comparación exacta), dimensiones y SHA-256. Sin cambios de estado.\n";
