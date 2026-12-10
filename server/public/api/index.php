<?php
declare(strict_types=1);
ini_set('display_errors','0');
header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');
header('X-Content-Type-Options: nosniff');
header('Strict-Transport-Security: max-age=31536000');
function sendResponse(array $response): never {
    http_response_code($response[0]);
    echo json_encode($response[1],JSON_UNESCAPED_UNICODE|JSON_THROW_ON_ERROR);
    exit;
}
try {
    $privateRoot=$_SERVER['MANILLAS_ROOT']??(getenv('MANILLAS_ROOT') ?: dirname(__DIR__,2));
    require $privateRoot.'/src/Core.php';
    $config=require (getenv('MANILLAS_CONFIG') ?: $privateRoot.'/config.php');
    if (!preg_match('/\A[0-9a-f]{64}\z/D',$config['identity_key']??'')) throw new RuntimeException('Identity key missing');
    securityGate($config,$_SERVER);
    $app=new App(connectDb($config),$config,$_SERVER['REMOTE_ADDR']);
    $route=$_GET['r']??'';
    if(!is_string($route)) reject(404,'NOT_FOUND','Ruta desconocida');
    $method=$_SERVER['REQUEST_METHOD'];
    $in=[];
    if($method==='POST') {
        if((int)($_SERVER['CONTENT_LENGTH']??0)>150000) reject(413,'TOO_LARGE','Solicitud demasiado grande');
        if(strtolower(explode(';',$_SERVER['CONTENT_TYPE']??'')[0])!=='application/json') reject(415,'JSON_REQUIRED','Use application/json');
        $raw=file_get_contents('php://input',false,null,0,150001);
        if(strlen($raw)>150000) reject(413,'TOO_LARGE','Solicitud demasiado grande');
        try { $in=json_decode($raw,true,64,JSON_THROW_ON_ERROR); }
        catch(JsonException $e) { reject(400,'INVALID_JSON','JSON inválido'); }
        if(!is_array($in)||array_is_list($in) && $in!==[]) reject(400,'INVALID_JSON','Se requiere un objeto JSON');
    }
    if($route==='login' && $method==='POST') sendResponse($app->login($in));
    $header=$_SERVER['HTTP_AUTHORIZATION']??'';
    if(!preg_match('/\ABearer ([0-9a-f]{64})\z/D',$header,$m)) reject(401,'UNAUTHENTICATED','Inicie sesión');
    $user=$app->authenticate($m[1]);
    $key=$_SERVER['HTTP_IDEMPOTENCY_KEY']??'';
    if($method==='GET') {
        switch($route) {
            case 'me': sendResponse(result('OK','Sesión vigente',['user'=>$user]));
            case 'checkpoints':
                sendResponse(result('OK','Puntos de control',['checkpoints'=>query($app->db,'SELECT id,name FROM checkpoints WHERE active=1 ORDER BY id')->fetchAll()]));
            case 'available-bands':
                $app->deliveryAccess($user);
                // Cinco dígitos fijos: el orden del texto coincide con el numérico.
                $numbers=query($app->db,'SELECT number FROM wristbands WHERE buyer_id IS NULL ORDER BY number ASC LIMIT 15')->fetchAll(PDO::FETCH_COLUMN);
                sendResponse(result('OK','Manillas disponibles',['numbers'=>$numbers]));
            case 'qr-image':
                $number=numberValue($_GET['number']??null);
                $image=$app->originalImage($user,$number);
                header('Content-Type: image/png');
                header('Cache-Control: private, no-store, max-age=0');
                header('Pragma: no-cache');
                header('Content-Length: '.strlen($image['bytes']));
                header('Content-Disposition: inline; filename="'.$number.'.png"');
                header('X-Original-QR-SHA256: '.$image['sha256']);
                echo $image['bytes'];exit;
            case 'validation-band':
                $number=numberValue($_GET['number']??null);
                sendResponse(result('OK','Manilla para validación',['band'=>$app->validationBand($user,$number)]+$app->validationHistory($user,$number)));
            case 'validation-history':
                $before=isset($_GET['before'])?filter_var($_GET['before'],FILTER_VALIDATE_INT):null;
                if($before===false||($before!==null&&$before<1)) reject(422,'INVALID_CURSOR','Cursor inválido');
                sendResponse(result('OK','Historial limitado',$app->validationHistory($user,numberValue($_GET['number']??null),$before)));
            case 'band':
                $app->admin($user); sendResponse(result('OK','Manilla',['band'=>$app->band(numberValue($_GET['number']??null))]));
            case 'history':
                $app->admin($user); $number=numberValue($_GET['number']??null);
                $before=filter_var($_GET['before']??PHP_INT_MAX,FILTER_VALIDATE_INT);
                if($before===false||$before<1) reject(422,'INVALID_CURSOR','Cursor inválido');
                $rows=query($app->db,'SELECT a.id,a.event,a.result,a.previous_state,a.next_state,a.reason,a.client_ip,a.created_at,u.username AS actor,c.name AS checkpoint FROM audit a JOIN wristbands w ON w.id=a.wristband_id JOIN users u ON u.id=a.actor_id LEFT JOIN checkpoints c ON c.id=a.checkpoint_id WHERE w.number=? AND a.id<? ORDER BY a.id DESC LIMIT 100',[$number,$before])->fetchAll();
                sendResponse(result('OK','Historial',['history'=>$rows,'next_before'=>count($rows)===100?$rows[99]['id']:null]));
            case 'stats':
                $app->admin($user);
                $s=query($app->db,"SELECT COUNT(*) AS total,COALESCE(SUM(buyer_id IS NOT NULL),0) AS assigned,COALESCE(SUM(state='inside'),0) AS inside FROM wristbands")->fetch();
                sendResponse(result('OK','Resumen',['stats'=>$s]));
            case 'users':
                $app->admin($user); sendResponse(result('OK','Usuarios',['users'=>query($app->db,'SELECT id,username,display_name,role,active FROM users ORDER BY id')->fetchAll()]));
        }
    }
    if($method==='POST') {
        switch($route) {
            case 'logout':
                query($app->db,'DELETE FROM tokens WHERE token_hash=?',[hash('sha256',$m[1])]); sendResponse(result('LOGGED_OUT','Sesión cerrada'));
            case 'move': sendResponse($app->move($user,$in,$key));
            case 'move-number': sendResponse($app->move($user,$in,$key,true));
            case 'unlock': sendResponse($app->unlock($user,$in,$key));
            case 'assign': sendResponse($app->assign($user,$in,$key));
            case 'import': sendResponse($app->import($user,$in,$key));
            case 'users/create':
                $app->admin($user);
                $username=textValue($in['username']??null,80,'Usuario');
                if(!preg_match('/\A[A-Za-z0-9_.-]{3,80}\z/D',$username)) reject(422,'INVALID_INPUT','Usuario: 3 a 80 letras ASCII, números, punto, guion');
                $name=textValue($in['name']??null,120,'Nombre');
                $password=$in['password']??'';
                if(!is_string($password)||strlen($password)<12||strlen($password)>72) reject(422,'INVALID_INPUT','Contraseña: 12 a 72 caracteres');
                $role=$in['role']??'';
                if(!in_array($role,['operator','admin'],true)) reject(422,'INVALID_INPUT','Perfil inválido');
                sendResponse($app->atomic($user,$key,$route,$in,function($id) use($app,$user,$username,$name,$password,$role) {
                    if(query($app->db,'SELECT id FROM users WHERE username=?',[$username])->fetch()) return result('USER_EXISTS','Usuario ya existente',[],409);
                    query($app->db,'INSERT INTO users(username,display_name,password_hash,role) VALUES (?,?,?,?)',[$username,$name,password_hash($password,PASSWORD_DEFAULT),$role]);
                    $app->audit($id,$user,null,null,'user_create','USER_CREATED',null,null,$username.' / '.$role);
                    return result('USER_CREATED','Cuenta individual creada');
                }));
            case 'users/status':
                $app->admin($user);
                $target=$in['user_id']??null; $active=$in['active']??null;
                if(!is_int($target)||!is_bool($active)||$target===$user['id']||(string)$target===(string)$user['id']) reject(422,'INVALID_INPUT','Seleccione otra cuenta y un estado válido');
                sendResponse($app->atomic($user,$key,$route,$in,function($id) use($app,$user,$target,$active) {
                    $u=query($app->db,'SELECT id,username FROM users WHERE id=? FOR UPDATE',[$target])->fetch();
                    if(!$u) return result('UNKNOWN_USER','Usuario desconocido',[],404);
                    query($app->db,'UPDATE users SET active=? WHERE id=?',[(int)$active,$target]);
                    query($app->db,'DELETE FROM tokens WHERE user_id=?',[$target]);
                    $app->audit($id,$user,null,null,'user_status','USER_UPDATED',null,null,$u['username'].' active='.(int)$active);
                    return result('USER_UPDATED','Estado actualizado y sesiones revocadas');
                }));
        }
    }
    reject(404,'NOT_FOUND','Ruta o método desconocido');
} catch(ApiError $e) {
    sendResponse(result($e->apiCode,$e->getMessage(),[], $e->status));
} catch(Throwable $e) {
    $reference=bin2hex(random_bytes(6));
    // Sin cuerpos, contraseñas, tokens ni cédulas en los logs.
    error_log('manillas error '.$reference.' type='.get_class($e).' code='.$e->getCode());
    sendResponse([503,['code'=>'SERVER_ERROR','message'=>'Sin confirmación del servidor','reference'=>$reference]]);
}


