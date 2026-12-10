<?php
declare(strict_types=1);
if(PHP_SAPI!=='cli') { http_response_code(404); exit; }
require dirname(__DIR__).'/src/Core.php';
$config=require dirname(__DIR__).'/config.php';
$db=connectDb($config);
$command=$argv[1]??'';
if($command==='migrate') {
    // Solo instalación inicial. La tabla users existente hace fallar esta migración.
    $db->exec(file_get_contents(dirname(__DIR__).'/migrations/001_initial.sql'));
    echo "Migración inicial aplicada.\n"; exit;
}
if($command==='user') {
    $username=$argv[2]??''; $role=$argv[3]??''; $name=$argv[4]??$username;
    if(!preg_match('/\A[A-Za-z0-9_.-]{3,80}\z/D',$username)||!in_array($role,['admin','operator'],true)) exit("Uso: php manage.php user usuario admin|operator 'Nombre'\nContraseña por STDIN (12-72 caracteres).\n");
    $password=rtrim(fgets(STDIN),"\r\n");
    if(strlen($password)<12||strlen($password)>72) exit("Contraseña inválida.\n");
    query($db,'INSERT INTO users(username,display_name,password_hash,role) VALUES (?,?,?,?)',[$username,$name,password_hash($password,PASSWORD_DEFAULT),$role]);
    echo "Usuario creado.\n"; exit;
}
if($command==='cleanup') {
    query($db,'DELETE FROM tokens WHERE expires_at<UTC_TIMESTAMP()');
    query($db,'DELETE FROM login_limits WHERE window_start<UTC_TIMESTAMP()-INTERVAL 1 DAY');
    echo "Sesiones vencidas eliminadas. Auditoría y operaciones conservadas.\n"; exit;
}
exit("Comandos: migrate | user | cleanup\n");
