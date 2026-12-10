# Despliegue en hosting compartido

## Requisitos y estructura

PHP 8.2+ con PDO MySQL, JSON, OpenSSL y hash; MySQL 8.0+ con InnoDB (validado con MySQL 8.4.13); Apache 2.4 con mod_authz_host, mod_authz_core, mod_rewrite y mod_setenvif. HTTPS con certificado válido y renovación automática. mod_headers aplica las cabeceras de seguridad. El panel no necesita Node, Composer ni compilación en el hosting.

Crear una base y usuarios exclusivos del proyecto, sin compartir tablas o cuentas con otro sistema. Codificación utf8mb4; number y username usan ascii_bin y QR usa VARBINARY(6), por lo que la igualdad y la unicidad del QR distinguen mayúsculas. Todas las fechas se guardan en UTC.

Opción preferida: subir server/ fuera de otras aplicaciones y hacer que el DocumentRoot del subdominio apunte a server/public/. Solo public/ debe ser accesible por web.

En cPanel con directorio público fijo:

- /home/CUENTA/manillas-private/: src/, bin/, migrations/, config.php.
- /home/CUENTA/public_html/evento/: contenido de server/public/, incluidas ambas .htaccess.
- En public_html/evento/api/.htaccess agregar: SetEnv MANILLAS_ROOT "/home/CUENTA/manillas-private".
- El código toma la raíz de una variable del servidor, nunca de cabeceras del cliente. Si el proveedor no propaga SetEnv a PHP-FPM, configurar esa variable en el pool/vhost o fijar $privateRoot a la ruta privada en api/index.php.
- No subir tests/, .tools/, android/, CSV reales, configuración o respaldos a public_html.
- Confirmar que las URL /src/Core.php, /config.php, /migrations/001_initial.sql y /bin/manage.php devuelvan 404/403.

## Base y configuración

1. Crear una base vacía, por ejemplo CUENTA_manillas, desde cPanel. Usar una cuenta de migraciones con DDL y otra cuenta de aplicación para operaciones diarias.
2. Copiar config.example.php como config.php en el directorio privado. Configurar DSN, credenciales, IPs públicas y clave de identidad.
3. Generar la clave con: php -r "echo bin2hex(random_bytes(32)), PHP_EOL;". No reutilizarla en otra aplicación. Respaldarla cifrada junto a la base. Cambiarla sin migrar los identificadores impediría verificar las cédulas existentes.
4. Importar migrations/001_initial.sql con phpMyAdmin, o ejecutar php bin/manage.php migrate usando las credenciales de migración. Es una migración inicial que se ejecuta una sola vez. MySQL hace commits implícitos en DDL: si falla parcialmente, revisar las tablas antes de reintentar.
5. En config.php, cambiar a las credenciales limitadas de ejecución.
6. Crear la cuenta inicial: php bin/manage.php user admin.evento admin "Administrador del evento". La contraseña se lee desde STDIN (12 a 72 caracteres), no como argumento. En terminal Unix, ocultar el eco con stty -echo y restablecer stty echo tras introducirla.
7. Crear cuentas individuales desde el panel; no hay cuentas ni contraseñas de producción predeterminadas. El comando CLI user también permite cuentas de operador.
8. Ajustar nombres de puntos en checkpoints con phpMyAdmin antes del evento. Para desactivar usar active=0; conservar filas referenciadas por historial. La API proporciona los puntos activos.

Permisos recomendados para la cuenta de ejecución: SELECT en tablas de aplicación; INSERT en users, tokens, buyers, wristbands, operations, audit, login_limits; UPDATE en users, buyers, wristbands, operations, system_settings, login_limits; DELETE solo en tokens y login_limits. No conceder UPDATE/DELETE sobre audit ni DELETE sobre operations/wristbands/buyers. DDL solo para migraciones. En proveedores sin permisos por tabla, el aislamiento queda limitado a una cuenta con acceso a esta base exclusiva.

config.php debe ser legible por PHP y el administrador del hosting, sin acceso público (600 o 640 según el pool). Desactivar display_errors y guardar logs fuera del directorio público. La API no registra cuerpos, contraseñas, tokens ni cédulas completas en sus logs.

## Filtro de IP antes de PHP, sin proxy

Sustituir la IP de documentación 203.0.113.10 por IPs públicas REALES de salida. Configurar la misma lista exacta en config.php y public/api/.htaccess:

    Require ip IP_FIJA_VPN IP_FIJA_OFICINA

IPs separadas con espacios, sin comas. Se admiten IPv4 e IPv6 exactas. No autorizar rangos de la operadora móvil ni 0.0.0.0/0. Se puede generar el archivo completo desde config.php:

    php /home/CUENTA/manillas-private/bin/render-ip-filter.php > /home/CUENTA/public_html/evento/api/.htaccess

Revisar el resultado y mantener el bloque de protección del origen si se usa proxy. El generador incluye la ruta privada, HTTPS obligatorio y Authorization. Generarlo nuevamente después de mover los archivos al hosting.

Require ip se ejecuta en la fase de autorización de Apache, antes del handler PHP, y cubre TODO /api, incluido login y rutas inexistentes. El proveedor debe permitir las directivas .htaccess con AllowOverride AuthConfig FileInfo Limit Options, o configurar su equivalente en el vhost. Si se ignora .htaccess o se usa Nginx, pedir la regla equivalente ANTES de PHP: el filtro PHP por sí solo no satisface este requisito.

La API rechaza HTTP, sin redirigir peticiones que pueden contener contraseñas. Acceder siempre por HTTPS. Configurar también el panel solo por HTTPS en el hosting. HSTS no sustituye el certificado ni la configuración de TLS. La app rechaza HTTP, certificados inválidos y redirecciones; no contiene excepciones de confianza.

Con PHP-FPM, comprobar que Authorization llegue al script. Algunos proveedores requieren CGIPassAuth On en el vhost. No habilitar CORS abierto: el panel es del mismo origen y la APK usa HTTPS directamente.

## Proxy confiable y protección del origen

PHP nunca interpreta X-Forwarded-For. Solo usa REMOTE_ADDR, normalizado por el servidor web.

El proveedor debe configurar mod_remoteip en el vhost; no puede resolverse correctamente solo desde .htaccess:

    RemoteIPHeader X-Forwarded-For
    RemoteIPTrustedProxy IP_DEL_PROXY_1
    RemoteIPTrustedProxy IP_DEL_PROXY_2

El proxy debe SOBRESCRIBIR la cabecera con la IP verificada del cliente. Configurar únicamente IPs reales y acotadas del proxy; nunca confiar en cualquier emisor.

En el firewall del origen, permitir HTTP/HTTPS únicamente desde los proxies. Si el hosting no ofrece firewall, el proveedor puede comprobar el peer físico mediante una regla adicional de vhost, combinada con la IP cliente:

    <Directory "/home/CUENTA/public_html/evento/api">
      <RequireAll>
        Require ip IP_FIJA_VPN IP_FIJA_OFICINA
        Require expr "%{CONN_REMOTE_ADDR} == 'IP_DEL_PROXY_1' || %{CONN_REMOTE_ADDR} == 'IP_DEL_PROXY_2'"
      </RequireAll>
    </Directory>

Debe exigirse tanto peer del proxy como cliente autorizado. Evitar que otra regla paralela vuelva a permitir acceso. REMOTE_ADDR después de mod_remoteip representa al cliente y no sirve para verificar el peer físico. Cubrir todos los vhosts, IPv4/IPv6 y puerto 80 del origen. Preferir firewall.

Mantener TLS entre proxy y origen. Se exige HTTPS=on al llegar al handler. Si el proveedor termina TLS antes de Apache, deberá proporcionar una marca HTTPS verificada desde el proxy y ajustar la regla de transporte de forma equivalente, sin confiar en cabeceras arbitrarias.

Si no se puede normalizar la IP de forma confiable y bloquear el acceso directo al origen, usar el modo sin proxy con acceso restringido a las IPs fijas. Confirmar con el proveedor antes de operar.

## Android con datos móviles e IP fija

1. Configurar un gateway VPN con IP pública fija, por ejemplo WireGuard administrado por el organizador. El hosting compartido no ejecuta la VPN.
2. Instalar el cliente VPN en Android y enrutar el tráfico de la API hacia ese gateway. Un túnel completo con bloqueo sin VPN facilita controlar IPv4 e IPv6.
3. Autorizar la IP pública de salida del gateway en Apache y PHP. Para IPv6, autorizar una IP fija exacta o enrutar/bloquear IPv6 para evitar salida por la operadora.
4. Instalar dist/Umbral-pruebas.apk habilitando la fuente elegida. Requiere Android 6.0+ y cámara. Con ADB: adb install -r dist/Umbral-pruebas.apk.
5. Desactivar Wi-Fi, activar datos y VPN. La APK 1.1 utiliza https://api3.supplytechnologyec.com/api/index.php de forma fija. Ingresar solo usuario y contraseña; la API debe estar instalada en ese dominio.
6. Autorizar cámara, seleccionar punto y modo. Escanear las manillas importadas.
7. Desconectar VPN: login y consultas deben devolver 403 por IP, incluso con X-Forwarded-For falsificado.
8. Reconectar VPN y reintentar la operación pendiente con el mismo usuario. No borrar datos ni reinstalar: se conserva el UUID cifrado.

Ver una IP fija en otro sitio no prueba que la API use esa ruta. Confirmar IP cliente y peer en los logs del hosting. El panel también necesita una IP de salida autorizada.

## Mantenimiento y alcance de auditoría

Respaldar base y clave juntas. No eliminar operaciones durante el evento: un reintento tardío debe obtener su resultado original. El historial conserva entradas, salidas y desbloqueos. La cuenta SQL limitada reduce cambios accidentales, pero no hace la auditoría inviolable frente a un administrador de base de datos. Exportar respaldos si se necesita evidencia independiente.

Cron opcional: php /ruta/privada/bin/manage.php cleanup. Elimina tokens vencidos y límites antiguos; conserva auditoría y operaciones. Desactivar una cuenta desde el panel revoca sus sesiones. La API consulta active y perfil en cada petición. Las contraseñas usan password_hash; los tokens de 256 bits se guardan como SHA-256 en la base y vencen a las 12 horas por defecto.

## Referencias

- [Apache: Require ip](https://httpd.apache.org/docs/current/mod/mod_authz_host.html).
- [Apache: proxies y mod_remoteip](https://httpd.apache.org/docs/current/en/mod/mod_remoteip.html).
- [MySQL: lecturas con bloqueo](https://dev.mysql.com/doc/refman/8.4/en/innodb-locking-reads.html).
- [CameraX: ImageAnalysis](https://developer.android.com/media/camera/camerax/analyze).
- [ML Kit: QR con modelo incluido](https://developers.google.com/ml-kit/vision/barcode-scanning/android).

## Administrador inicial sin SSH

Si el hosting no ofrece terminal, generar el hash localmente con PHP y una contraseña leída desde STDIN:

    php -r "echo password_hash(rtrim(fgets(STDIN)), PASSWORD_DEFAULT), PHP_EOL;"

Después, desde phpMyAdmin de la base exclusiva, insertar el hash generado (sin comillas añadidas dentro del valor):

    INSERT INTO users(username,display_name,password_hash,role)
    VALUES ('admin.evento','Administrador del evento','HASH_GENERADO','admin');

Usar una contraseña de 12 a 72 caracteres y eliminar cualquier archivo temporal que la contenga. No publicar un instalador o script de bootstrap en la web. Una vez creada esa cuenta, crear las demás en el panel.
