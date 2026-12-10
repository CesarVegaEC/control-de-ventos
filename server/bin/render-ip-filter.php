<?php
declare(strict_types=1);
if(PHP_SAPI!=='cli')exit;
$root=dirname(__DIR__);
$config=require (getenv('MANILLAS_CONFIG')?:$root.'/config.php');
$ips=$config['allowed_ips']??[];
foreach($ips as $ip)if(!is_string($ip)||inet_pton($ip)===false)throw new RuntimeException('IP exacta inválida');
echo "# Generado desde config.php; copiar al directorio publico api.\n";
echo count($ips)?"Require ip ".implode(' ',$ips)."\n":"Require all denied\n";
echo 'SetEnv MANILLAS_ROOT "'.str_replace('\\','/',$root)."\"\n";
echo <<<'APACHE'
Options -Indexes
LimitRequestBody 150000
ErrorDocument 403 default
SetEnvIf Authorization "(.*)" HTTP_AUTHORIZATION=$1
RewriteEngine On
RewriteCond %{HTTPS} !=on
RewriteRule ^ - [F,L]
APACHE;
echo "\n";
