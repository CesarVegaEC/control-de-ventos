<?php
declare(strict_types=1);
if(PHP_SAPI!=='cli-server'||!in_array($_SERVER['REMOTE_ADDR'],['127.0.0.1','127.0.0.2'],true)){http_response_code(403);exit;}
// EXCLUSIVO de las pruebas locales: simula HTTPS para alcanzar lógica de la API.
// Nunca publicar este router. No verifica el TLS ni las reglas Apache.
if(parse_url($_SERVER['REQUEST_URI'],PHP_URL_PATH)==='/api/index.php'){
    $_SERVER['HTTPS']='on';require dirname(__DIR__).'/server/public/api/index.php';return true;
}
return false;
