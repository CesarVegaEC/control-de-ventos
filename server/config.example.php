<?php
declare(strict_types=1);
// Copiar a config.php FUERA del directorio público. Nunca publicar este archivo.
return [
    'dsn' => 'mysql:host=localhost;dbname=evento_manillas;charset=utf8mb4',
    'db_user' => 'evento_app',
    'db_password' => 'CAMBIAR',
    // Generar: php -r "echo bin2hex(random_bytes(32)), PHP_EOL;"
    'identity_key' => 'REEMPLAZAR_POR_64_CARACTERES_HEXADECIMALES_ALEATORIOS',
    // IPs exactas (IPv4/IPv6). Mantener sincronizadas con public/api/.htaccess.
    'allowed_ips' => ['203.0.113.10'],
    'import_count' => 1000,
    'token_hours' => 12,
    // Ruta privada fuera del DocumentRoot; PNG originales y manifest.json verificados.
    'original_qr_directory' => __DIR__.'/private/qr-originals',
];
