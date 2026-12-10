<?php
declare(strict_types=1);
if(PHP_SAPI!=='cli')exit;
require dirname(__DIR__).'/server/src/Core.php';
$mode=$argv[1]??'';
$path=__DIR__.'/runtime/config.php';
$port=(int)(getenv('MANILLAS_TEST_PORT')?:33317);
if($port<1024||$port>65535)throw new RuntimeException('Invalid test port');
if($mode==='setup'){
    if(file_exists($path))exit("Fixture already exists. Use teardown first.\n");
    $name='manillas_test_'.bin2hex(random_bytes(6));
    $imageRoot=__DIR__.'/runtime/original-images';
    if(!is_dir($imageRoot))mkdir($imageRoot,0700,true);
    foreach(glob(dirname(__DIR__).'/server/private/qr-originals/*.png') as $source)copy($source,$imageRoot.'/'.basename($source));
    copy(dirname(__DIR__).'/server/private/qr-originals/manifest.json',$imageRoot.'/manifest.json');
    $config=['dsn'=>'mysql:host=127.0.0.1;port='.$port.';dbname='.$name.';charset=utf8mb4','db_user'=>'root','db_password'=>'','identity_key'=>bin2hex(random_bytes(32)),'allowed_ips'=>['127.0.0.1'],'import_count'=>1000,'token_hours'=>12,'original_qr_directory'=>$imageRoot];
    $root=new PDO('mysql:host=127.0.0.1;port='.$port.';charset=utf8mb4','root','');
    $root->exec('CREATE DATABASE '.$name.' CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci');
    file_put_contents($path,"<?php\nreturn ".var_export($config,true).";\n");
    $db=connectDb($config);$db->exec(file_get_contents(dirname(__DIR__).'/server/migrations/001_initial.sql'));
    foreach([['admin','admin'],['op1','operator'],['op2','operator']] as [$u,$r])
        query($db,'INSERT INTO users(username,display_name,password_hash,role) VALUES (?,?,?,?)',[$u,$u,password_hash('Test-password-2026!',PASSWORD_DEFAULT),$r]);
    echo json_encode(['database'=>$name,'version'=>$db->query('SELECT VERSION()')->fetchColumn()]);exit;
}
$config=require $path;$db=connectDb($config);
if($mode==='teardown'){
    preg_match('/dbname=(manillas_test_[0-9a-f]{12});/',$config['dsn'],$m);
    if(!$m)throw new RuntimeException('Unsafe test database name');
    $db->exec('DROP DATABASE '.$m[1]);unlink($path);echo "Test database removed\n";exit;
}
if(str_starts_with($mode,'image-')){
    $n=numberValue($argv[2]??'00007');$file=$config['original_qr_directory'].'/'.$n.'.png';
    $manifest=json_decode(file_get_contents($config['original_qr_directory'].'/manifest.json'),true);
    if($mode==='image-hide'){if(is_file($file))unlink($file);}
    elseif($mode==='image-corrupt'){file_put_contents($file,'invalid png');}
    elseif($mode==='image-db-mismatch'){$q=$manifest['images'][$n]['qr'];$other=strtoupper($q)===$q?strtolower($q):strtoupper($q);query($db,'UPDATE wristbands SET qr=? WHERE number=?',[$other,$n]);}
    elseif($mode==='image-restore'){copy(dirname(__DIR__).'/server/private/qr-originals/'.$n.'.png',$file);query($db,'UPDATE wristbands SET qr=? WHERE number=?',[$manifest['images'][$n]['qr'],$n]);}
    elseif($mode==='image-check-case'){
        $q=$manifest['images'][$n]['qr'];$other=strtoupper($q)===$q?strtolower($q):strtoupper($q);
        $db->beginTransaction();try{query($db,'INSERT INTO wristbands(number,qr) VALUES (?,?)',['99998',$other]);if(!query($db,'SELECT number FROM wristbands WHERE qr=?',[$q])->fetch())throw new RuntimeException('Exact QR missing');}finally{$db->rollBack();}
    }
    else throw new RuntimeException('Unknown image fixture');
    echo 'OK';exit;
}
if($mode==='lock'){
    $db->beginTransaction();query($db,'SELECT id FROM wristbands WHERE number=? FOR UPDATE',[$argv[2]]);
    echo "LOCKED\n";flush();usleep(1000000);$db->commit();exit;
}
if($mode==='band'){echo json_encode((new App($db,$config,'127.0.0.1'))->band('00001'));exit;}
if($mode==='audit'){
    $rows=query($db,'SELECT a.*,u.username AS actor,c.name AS point,w.number FROM audit a JOIN users u ON u.id=a.actor_id LEFT JOIN checkpoints c ON c.id=a.checkpoint_id LEFT JOIN wristbands w ON w.id=a.wristband_id ORDER BY a.id')->fetchAll();
    echo json_encode(['audit'=>$rows,'count'=>(int)$db->query('SELECT COUNT(*) FROM wristbands')->fetchColumn(),'operations'=>(int)$db->query('SELECT COUNT(*) FROM operations')->fetchColumn()]);exit;
}
if($mode==='fail-audit'){
    $db->exec("CREATE TRIGGER test_fail_audit BEFORE INSERT ON audit FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected audit failure'");exit;
}
if($mode==='restore-audit'){$db->exec('DROP TRIGGER test_fail_audit');exit;}
if($mode==='gate'){
    $checks=0;
    foreach([
        [['REMOTE_ADDR'=>'198.51.100.8','HTTPS'=>'on','HTTP_X_FORWARDED_FOR'=>'127.0.0.1'],'IP_DENIED'],
        [['REMOTE_ADDR'=>'127.0.0.1','HTTPS'=>'off'],'HTTPS_REQUIRED']
    ] as [$server,$code]){
        try{securityGate($config,$server);throw new RuntimeException('Gate failed');}catch(ApiError $e){if($e->apiCode!==$code)throw $e;++$checks;}
    }
    securityGate($config,['REMOTE_ADDR'=>'127.0.0.1','HTTPS'=>'on']);++$checks;
    if(!ipAllowed('2001:db8::1',['2001:0db8:0:0:0:0:0:1']))throw new RuntimeException('IPv6 equivalence');++$checks;
    echo $checks;exit;
}



