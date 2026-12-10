<?php
declare(strict_types=1);
final class ApiError extends RuntimeException {
    public function __construct(public int $status, public string $apiCode, string $message) { parent::__construct($message); }
}
function reject(int $status, string $code, string $message): never { throw new ApiError($status, $code, $message); }
function result(string $code, string $message, array $extra = [], int $status = 200): array {
    return [$status, ['code' => $code, 'message' => $message] + $extra];
}
function numberValue(mixed $value): string {
    if (!is_string($value) || !preg_match('/\A[0-9]{5}\z/D', $value)) reject(422, 'INVALID_NUMBER', 'Use cinco dígitos, incluidos los ceros iniciales');
    return $value;
}
function qrValue(mixed $value): string {
    if (!is_string($value) || !preg_match('/\A[A-Za-z0-9]{1,6}\z/D', $value)) reject(422, 'INVALID_QR', 'QR alfanumérico de uno a seis caracteres');
    return $value;
}
function identityValue(mixed $value): string {
    if (!is_string($value) || !preg_match('/\A[0-9]{6,20}\z/D', $value)) reject(422, 'INVALID_IDENTITY', 'Cédula: entre 6 y 20 dígitos, sin espacios');
    return $value;
}
function textValue(mixed $value, int $max, string $label): string {
    if (!is_string($value) || trim($value) === '' || strlen(trim($value)) > $max || preg_match('/[\x00-\x1F]/', $value)) reject(422, 'INVALID_INPUT', $label . ' obligatorio o demasiado largo');
    return trim($value);
}
function parseCsv(string $csv, int $expected): array {
    if (strlen($csv) > 100000) reject(422, 'INVALID_CSV', 'CSV demasiado grande');
    $fp = fopen('php://temp', 'r+'); fwrite($fp, preg_replace('/\A\xEF\xBB\xBF/', '', $csv)); rewind($fp);
    if (fgetcsv($fp, 0, ',', '"', '') !== ['number','qr']) reject(422, 'INVALID_CSV', 'Cabecera exacta requerida: number,qr');
    $rows = []; $numbers = []; $qrs = []; $line = 1;
    while (($row = fgetcsv($fp, 0, ',', '"', '')) !== false) {
        ++$line;
        if (count($row) !== 2) reject(422, 'INVALID_CSV', "Fila $line: se requieren dos columnas");
        try { $n = numberValue($row[0]); $q = qrValue($row[1]); }
        catch (ApiError $e) { reject(422, 'INVALID_CSV', "Fila $line: " . $e->getMessage()); }
        // Prefijos evitan conversión automática de claves numéricas en PHP.
        if (isset($numbers['n'.$n]) || isset($qrs['q'.$q])) reject(422, 'INVALID_CSV', "Duplicado en fila $line");
        $numbers['n'.$n] = true; $qrs['q'.$q] = true; $rows[] = [$n,$q];
    }
    fclose($fp);
    if (count($rows) !== $expected) reject(422, 'INVALID_CSV', "Se requieren exactamente $expected manillas");
    return $rows;
}
function canonical(array $input): array {
    if (!array_is_list($input)) ksort($input, SORT_STRING);
    foreach ($input as $key => $value) if (is_array($value)) $input[$key] = canonical($value);
    return $input;
}
function connectDb(array $config): PDO {
    $db = new PDO($config['dsn'], $config['db_user'], $config['db_password'], [PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION, PDO::ATTR_EMULATE_PREPARES => false, PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC]);
    $db->exec("SET time_zone = '+00:00'");
    $db->exec('SET SESSION TRANSACTION ISOLATION LEVEL READ COMMITTED');
    return $db;
}
function query(PDO $db, string $sql, array $args = []): PDOStatement { $s=$db->prepare($sql); $s->execute($args); return $s; }
function ipAllowed(string $ip, array $allowed): bool {
    $packed = @inet_pton($ip);
    if ($packed === false) return false;
    foreach ($allowed as $candidate) if ($packed === @inet_pton($candidate)) return true;
    return false;
}
function securityGate(array $config, array $server): void {
    // REMOTE_ADDR debe normalizarse SOLO por mod_remoteip y proxies explícitos.
    // Nunca leer X-Forwarded-For ni CF-Connecting-IP desde PHP.
    if (!ipAllowed($server['REMOTE_ADDR'] ?? '', $config['allowed_ips'])) reject(403,'IP_DENIED','IP no autorizada');
    if (($server['HTTPS'] ?? '') !== 'on' && ($server['HTTPS'] ?? '') !== '1') reject(403,'HTTPS_REQUIRED','Se requiere HTTPS');
}
require_once __DIR__.'/OriginalImages.php';
final class App {
    private ?OriginalImages $originalImages=null;
    private function imageStore(): OriginalImages {
        return $this->originalImages??=new OriginalImages($this->config['original_qr_directory']??dirname(__DIR__).'/private/qr-originals');
    }
    public function originalImage(array $user,string $number): array {
        $this->validationAccess($user);$number=numberValue($number);
        $qr=query($this->db,'SELECT qr FROM wristbands WHERE number=?',[$number])->fetchColumn();
        if($qr===false)reject(404,'UNKNOWN_NUMBER','Número de manilla desconocido');
        return $this->imageStore()->load($number,$qr);
    }
    public function __construct(public PDO $db, public array $config, public string $ip) {}
    public function identityHash(string $identity): string { return hash_hmac('sha256', $identity, $this->config['identity_key']); }
    public function authenticate(string $token): array {
        $u=query($this->db, 'SELECT u.id,u.username,u.display_name,u.role FROM tokens t JOIN users u ON u.id=t.user_id WHERE t.token_hash=? AND t.expires_at>UTC_TIMESTAMP(6) AND u.active=1', [hash('sha256',$token)])->fetch();
        if (!$u) reject(401,'UNAUTHENTICATED','Sesión vencida o inválida'); return $u;
    }
    public function admin(array $user): void { if ($user['role'] !== 'admin') reject(403,'FORBIDDEN','Se requiere administrador'); }
    public function deliveryAccess(array $user): void {
        if (!in_array($user['role'] ?? '', ['operator','admin'], true)) reject(403,'FORBIDDEN','Se requiere operador o administrador para registrar entregas');
    }
    public function login(array $in): array {
        $username = textValue($in['username'] ?? null,80,'Usuario');
        $password = $in['password'] ?? '';
        if (!is_string($password) || strlen($password)>256) reject(422,'INVALID_INPUT','Contraseña inválida');
        // Límite por IP Y por cuenta, persistente y bajo bloqueo.
        $keys=[hash('sha256','ip:'.$this->ip),hash('sha256','user:'.$username)]; sort($keys);
        $this->db->beginTransaction();
        try {
            foreach ($keys as $key) {
                query($this->db,'INSERT IGNORE INTO login_limits VALUES (?,0,UTC_TIMESTAMP())',[$key]);
                $b=query($this->db,'SELECT *,TIMESTAMPDIFF(SECOND,window_start,UTC_TIMESTAMP()) AS age FROM login_limits WHERE bucket=? FOR UPDATE',[$key])->fetch();
                if ((int)$b['age']>=900) query($this->db,'UPDATE login_limits SET attempts=0,window_start=UTC_TIMESTAMP() WHERE bucket=?',[$key]);
                elseif ((int)$b['attempts']>=30) { $this->db->rollBack(); reject(429,'RATE_LIMIT','Demasiados intentos; espere 15 minutos'); }
                query($this->db,'UPDATE login_limits SET attempts=attempts+1 WHERE bucket=?',[$key]);
            }
            $u=query($this->db,'SELECT * FROM users WHERE username=?',[$username])->fetch();
            $ok=password_verify($password,$u['password_hash'] ?? '$2y$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2uheWG/igi');
            if (!$u || !$ok || !$u['active']) { $this->db->commit(); reject(401,'BAD_LOGIN','Credenciales inválidas'); }
            query($this->db, 'UPDATE login_limits SET attempts=GREATEST(0,attempts-1) WHERE bucket=?',[hash('sha256','ip:'.$this->ip)]);
            // Solo intentos fallidos cuentan para la IP compartida.
            query($this->db,'DELETE FROM login_limits WHERE bucket=?',[hash('sha256','user:'.$username)]);
            $token=bin2hex(random_bytes(32)); $hours=(int)$this->config['token_hours'];
            query($this->db,"INSERT INTO tokens VALUES (?,?,DATE_ADD(UTC_TIMESTAMP(6),INTERVAL $hours HOUR))",[hash('sha256',$token),$u['id']]);
            $this->db->commit();
            unset($u['password_hash']); return result('LOGGED_IN','Sesión iniciada',['token'=>$token,'user'=>array_intersect_key($u,array_flip(['id','username','display_name','role']))]);
        } catch (Throwable $e) { if($this->db->inTransaction()) $this->db->rollBack(); throw $e; }
    }
    public function atomic(array $user, string $id, string $route, array $in, callable $work): array {
        if (!preg_match('/\A[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}\z/D',$id)) reject(422,'INVALID_OPERATION','Se requiere UUID v4 en Idempotency-Key');
        $hash=hash_hmac('sha256',$route."\n".json_encode(canonical($in),JSON_THROW_ON_ERROR),$this->config['identity_key']);
        for($attempt=0;$attempt<3;$attempt++) {
            try {
                $this->db->beginTransaction();
                query($this->db,'INSERT INTO operations(id,user_id,request_hash) VALUES (?,?,?) ON DUPLICATE KEY UPDATE id=VALUES(id)',[$id,$user['id'],$hash]);
                $op=query($this->db,'SELECT * FROM operations WHERE id=? FOR UPDATE',[$id])->fetch();
                if ((string)$op['user_id'] !== (string)$user['id'] || !hash_equals($op['request_hash'],$hash)) reject(409,'IDEMPOTENCY_CONFLICT','Este identificador pertenece a otra operación');
                if ($op['response_json'] !== null) { $this->db->commit(); return [(int)$op['http_status'],json_decode($op['response_json'],true,512,JSON_THROW_ON_ERROR)]; }
                $response=$work($id);
                $response[1]['operation_id']=$id;
                query($this->db,'UPDATE operations SET response_json=?,http_status=? WHERE id=?',[json_encode($response[1],JSON_THROW_ON_ERROR|JSON_UNESCAPED_UNICODE),$response[0],$id]);
                $this->db->commit(); return $response;
            } catch(Throwable $e) {
                if($this->db->inTransaction()) $this->db->rollBack();
                if($e instanceof PDOException && in_array((int)($e->errorInfo[1] ?? 0),[1213,1205],true) && $attempt<2) { usleep(random_int(10000,70000)); continue; }
                throw $e;
            }
        }
        throw new RuntimeException('Transaction failed');
    }
    public function point(mixed $id): int {
        if (!is_int($id) || $id<1 || !query($this->db,'SELECT id FROM checkpoints WHERE id=? AND active=1',[$id])->fetch()) reject(422,'INVALID_CHECKPOINT','Seleccione un punto activo'); return $id;
    }
    public function audit(string $id,array $user,?array $band,?int $point,string $event,string $code,?string $before,?string $after,?string $reason=null): void {
        query($this->db,'INSERT INTO audit(operation_id,wristband_id,actor_id,checkpoint_id,event,result,previous_state,next_state,reason,client_ip) VALUES (?,?,?,?,?,?,?,?,?,?)',[$id,$band['id']??null,$user['id'],$point,$event,$code,$before,$after,$reason,$this->ip]);
    }
    public function band(string $number): array {
        $b=query($this->db,"SELECT w.number,w.state,w.buyer_id IS NOT NULL AS assigned,w.entered_at,c.name AS entered_checkpoint,b.identity_suffix,b.name AS buyer_name FROM wristbands w LEFT JOIN buyers b ON w.buyer_id=b.id LEFT JOIN checkpoints c ON c.id=w.entered_checkpoint_id WHERE w.number=?",[$number])->fetch();
        if(!$b) reject(404,'UNKNOWN_NUMBER','Número de manilla desconocido'); $b['buyer_identity']=$b['identity_suffix']===null?null:'••••'.$b['identity_suffix']; unset($b['identity_suffix']); return $b;
    }
    public function validationAccess(array $user): void {
        if (!in_array($user['role'] ?? '', ['operator','admin'], true)) reject(403,'FORBIDDEN','Se requiere operador o administrador');
    }
    public function validationBand(array $user,string $number): array {
        $this->validationAccess($user);
        $band=$this->band($number);
        $band['qr']=query($this->db,'SELECT qr FROM wristbands WHERE number=?',[$number])->fetchColumn();
        $band['original_image']=$this->imageStore()->descriptor($number,$band['qr']);
        return $band;
    }
    public function validationHistory(array $user,string $number,?int $before=null): array {
        $this->validationAccess($user); $this->band($number);
        return $this->limitedHistory($number,$before);
    }
    private function limitedHistory(string $number,?int $before=null): array {
        $records=query($this->db,"SELECT a.id,DATE_FORMAT(a.created_at,'%H:%i:%s') AS time,a.event,a.result,a.reason,c.name AS checkpoint,u.username AS operator FROM audit a JOIN wristbands w ON w.id=a.wristband_id JOIN users u ON u.id=a.actor_id LEFT JOIN checkpoints c ON c.id=a.checkpoint_id WHERE w.number=? AND a.id<? ORDER BY a.id DESC LIMIT 50",[$number,$before??PHP_INT_MAX])->fetchAll();
        $labels=['ENTRY_OK'=>'Ingreso autorizado','EXIT_OK'=>'Salida registrada','ALREADY_INSIDE'=>'Ya está dentro','ALREADY_OUTSIDE'=>'Ya consta fuera','UNASSIGNED'=>'Manilla sin asignar','ASSIGNED'=>'Entrega de manilla','ORIGINAL_IMAGE_UNAVAILABLE'=>'Imagen original del QR no disponible','UNLOCK_OK'=>'Desbloqueo administrativo','IDENTITY_MISMATCH'=>'Cédula no coincidente'];
        $history=[];
        foreach($records as $row) {
            $parts=array_filter([$row['checkpoint'],$row['reason'],$labels[$row['result']]??'Registro de manilla'],fn($v)=>$v!==null&&$v!=='');
            $description=implode(' / ',$parts);
            // Los motivos son texto libre: ocultar secuencias que pudieran ser cédulas.
            $description=preg_replace_callback('/[0-9]{6,}/',fn($m)=>'••••'.substr($m[0],-4),$description);
            $history[]=['time'=>$row['time'],'point_reason'=>$description,'operator'=>$row['operator']];
        }
        return ['history'=>$history,'next_before'=>count($records)===50?(string)$records[49]['id']:null];
    }
    public function move(array $user,array $in,string $key,bool $byNumber=false): array {
        $this->validationAccess($user);
        $value=$byNumber?numberValue($in['number']??null):qrValue($in['qr']??null);
        $point=$this->point($in['checkpoint_id']??null); $mode=$in['mode']??'';
        if(!in_array($mode,['entry','exit'],true)) reject(422,'INVALID_MODE','Modo inválido');
        $route=$byNumber?'move-number':'move';$inImageProof=$in['image_sha256']??null;
        return $this->atomic($user,$key,$route,$in,function($id) use($value,$point,$mode,$user,$byNumber,$inImageProof) {
            $column=$byNumber?'number':'qr'; // Solo valores internos, nunca texto del cliente.
            $b=query($this->db,"SELECT * FROM wristbands WHERE $column=? FOR UPDATE",[$value])->fetch();
            $before=$b?$b['state']:null; $after=$before;
            $extra=['approved'=>false];
            if(!$b) { $code=$byNumber?'UNKNOWN_NUMBER':'UNKNOWN_QR'; $message=$byNumber?'Número de manilla desconocido':'QR desconocido'; }
            elseif($b['buyer_id']===null) { $code='UNASSIGNED'; $message='Manilla sin asignar'; }
            elseif($byNumber && !(($image=$this->imageStore()->descriptor($b['number'],$b['qr']))['available'] && is_string($inProof=$inImageProof) && hash_equals($image['sha256'],$inProof))) { $code='ORIGINAL_IMAGE_UNAVAILABLE';$message='Imagen original del QR no disponible'; }
            elseif($mode==='entry' && $before==='inside') {
                $code='ALREADY_INSIDE'; $message='Ya está dentro';
                $p=query($this->db,'SELECT name FROM checkpoints WHERE id=?',[$b['entered_checkpoint_id']])->fetch();
                $extra+=['entered_at'=>$b['entered_at'],'entered_checkpoint'=>$p['name']??null];
            } elseif($mode==='exit' && $before==='outside') { $code='ALREADY_OUTSIDE'; $message='Ya consta fuera'; }
            else {
                $after=$mode==='entry'?'inside':'outside'; $code=$mode==='entry'?'ENTRY_OK':'EXIT_OK';
                $message=$mode==='entry'?'Ingreso autorizado':'Salida registrada'; $extra['approved']=true;
                if($mode==='entry') query($this->db,"UPDATE wristbands SET state='inside',entered_at=UTC_TIMESTAMP(6),entered_checkpoint_id=? WHERE id=?",[$point,$b['id']]);
                else query($this->db,"UPDATE wristbands SET state='outside',entered_at=NULL,entered_checkpoint_id=NULL WHERE id=?",[$b['id']]);
            }
            $event=$byNumber?$mode.'_number':$mode;
            $this->audit($id,$user,$b?:null,$point,$event,$code,$before,$after,$byNumber?'Validación por número':null);
            $details=$b?(['band'=>$this->band($b['number'])]+$this->limitedHistory($b['number'])):['band'=>null,'history'=>[],'next_before'=>null];
            return result($code,$message,$extra+['number'=>$b['number']??($byNumber?$value:null),'state'=>$after,'source'=>$byNumber?'number':'scan','server_time'=>gmdate('Y-m-d\TH:i:s\Z')]+$details);
        });
    }

    public function unlock(array $user,array $in,string $key): array {
        $this->admin($user); $number=numberValue($in['number']??null); $identity=identityValue($in['identity']??null);
        $reason=textValue($in['reason']??null,500,'Motivo'); $point=$this->point($in['checkpoint_id']??null);
        return $this->atomic($user,$key,'unlock',$in,function($id) use($number,$identity,$reason,$point,$user) {
            $b=query($this->db,'SELECT * FROM wristbands WHERE number=? FOR UPDATE',[$number])->fetch();
            $before=$b?$b['state']:null; $after=$before;
            if(!$b) { $code='UNKNOWN_NUMBER';$message='Número de manilla desconocido'; }
            elseif($b['buyer_id']===null) { $code='UNASSIGNED';$message='Manilla sin asignar'; }
            else {
                $buyer=query($this->db,'SELECT identity_hash FROM buyers WHERE id=?',[$b['buyer_id']])->fetch();
                if(!hash_equals($buyer['identity_hash'],$this->identityHash($identity))) { $code='IDENTITY_MISMATCH';$message='La cédula no coincide'; }
                elseif($before==='outside') { $code='ALREADY_OUTSIDE';$message='Ya consta fuera'; }
                else { $after='outside';$code='UNLOCK_OK';$message='Manilla desbloqueada'; query($this->db,"UPDATE wristbands SET state='outside',entered_at=NULL,entered_checkpoint_id=NULL WHERE id=?",[$b['id']]); }
            }
            $this->audit($id,$user,$b?:null,$point,'unlock',$code,$before,$after,$reason);
            return result($code,$message,['number'=>$number,'state'=>$after,'approved'=>$code==='UNLOCK_OK']);
        });
    }
    public function assign(array $user,array $in,string $key): array {
        $this->deliveryAccess($user); $identity=identityValue($in['identity']??null); $name=textValue($in['name']??null,120,'Nombre');
        $numbers=$in['numbers']??null;
        if(!is_array($numbers)||count($numbers)<1||count($numbers)>100) reject(422,'INVALID_INPUT','Asigne entre 1 y 100 manillas');
        foreach($numbers as $n) numberValue($n);
        if(count(array_unique($numbers))!==count($numbers)) reject(422,'DUPLICATE_NUMBER','Número repetido en la solicitud'); sort($numbers,SORT_STRING);
        return $this->atomic($user,$key,'assign',$in,function($id) use($identity,$name,$numbers,$user) {
            $bands=[];
            foreach($numbers as $n) {
                $b=query($this->db,'SELECT * FROM wristbands WHERE number=? FOR UPDATE',[$n])->fetch();
                if(!$b) return result('UNKNOWN_NUMBER',"Manilla $n desconocida",[],409);
                if($b['buyer_id']!==null) return result('ALREADY_ASSIGNED',"Manilla $n ya asignada",[],409);
                $bands[]=$b;
            }
            query($this->db,'INSERT INTO buyers(identity_hash,identity_suffix,name) VALUES (?,?,?) ON DUPLICATE KEY UPDATE id=LAST_INSERT_ID(id)',[$this->identityHash($identity),substr($identity,-4),$name]);
            $buyerId=$this->db->lastInsertId();
            foreach($bands as $b) {
                query($this->db,'UPDATE wristbands SET buyer_id=?,assigned_at=UTC_TIMESTAMP(6),assigned_by=? WHERE id=?',[$buyerId,$user['id'],$b['id']]);
                $this->audit($id,$user,$b,null,'assign','ASSIGNED',$b['state'],$b['state']);
            }
            return result('ASSIGNED','Manillas entregadas',['numbers'=>$numbers]);
        });
    }
    public function import(array $user,array $in,string $key): array {
        $this->admin($user); if(!is_string($in['csv']??null)) reject(422,'INVALID_CSV','Falta CSV');
        $rows=parseCsv($in['csv'],(int)$this->config['import_count']);
        return $this->atomic($user,$key,'import',$in,function($id) use($rows,$user) {
            $settings=query($this->db,'SELECT imported FROM system_settings WHERE id=1 FOR UPDATE')->fetch();
            if($settings['imported'] || query($this->db,'SELECT id FROM wristbands LIMIT 1')->fetch()) return result('ALREADY_IMPORTED','El lote inicial ya fue importado',[],409);
            foreach($rows as [$n,$qr]) query($this->db,'INSERT INTO wristbands(number,qr) VALUES (?,?)',[$n,$qr]);
            query($this->db,'UPDATE system_settings SET imported=1 WHERE id=1');
            $this->audit($id,$user,null,null,'import','IMPORTED',null,null,'Lote inicial: '.count($rows));
            return result('IMPORTED','Lote validado e importado',['count'=>count($rows)]);
        });
    }
}


