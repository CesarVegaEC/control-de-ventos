# Actualización APK 1.2 · PNG originales

Fecha: 1 de diciembre de 2026.

## Entrega

- dist/SHELIAK-pruebas-v1.2.apk: versión 1.2, versionCode 3, mismo identificador y certificado que la 1.1.
- dist/SHELIAK-api-qr-originales.zip: actualización PHP y los 1.000 PNG originales con manifiesto.
- dist/Umbral-entrega.zip: código fuente completo, imágenes, herramientas y APK actual.
- server/private/qr-originals/: copias exactas del lote proporcionado.
- docs/APK-1.2-PRUEBAS.md: resultados y comprobaciones pendientes.

## Qué cambia

Validación por número muestra el PNG original servido por la API. No genera otro dibujo a partir del texto, ni configura una máscara o corrección comunes. Conserva proporciones y márgenes mediante FIT_CENTER, ajuste de límites y decodificación sin muestreo.

Si falta la imagen, su contenido no coincide con la base, está alterada o falla la descarga, se muestra «Imagen original del QR no disponible». Validar entrada/salida queda deshabilitado. La API también exige la huella de la imagen verificada para un movimiento manual nuevo.

La pantalla principal tiene Punto de acceso y selector en la misma fila, y Modo y selector en otra fila horizontal. El selector ocupa el espacio restante. Los valores del selector pueden ocupar el alto necesario y el título ajusta su tamaño para evitar recortes.

El título se compone exactamente de:

    Sheliak-Eventos RSV
    Fiestas de Quito

Aceptar y escanear siguiente mide 104 dp, frente a los 52 dp de los botones normales. Mantiene texto centrado y contraste. No envía movimientos. El mismo QR se bloquea tras aceptar hasta retirarlo; esto también se aplica al resultado de una validación manual.

La API fija sigue siendo https://api3.supplytechnologyec.com/api/index.php.

## Archivos públicos y privados

NO extraer el ZIP completo dentro de public_html. Extraerlo primero en una carpeta de trabajo y copiar cada parte a su destino.

| Archivo del paquete | Destino |
| --- | --- |
| server/public/api/index.php | Carpeta PÚBLICA api del dominio de la API |
| server/src/Core.php | Carpeta PRIVADA src existente |
| server/src/OriginalImages.php | Carpeta PRIVADA src existente, archivo nuevo |
| server/bin/verify-original-images.php | Carpeta PRIVADA bin |
| server/private/qr-originals/*.png | Carpeta PRIVADA private/qr-originals |
| server/private/qr-originals/manifest.json | La misma carpeta PRIVADA de los PNG |
| server/private/.htaccess | Carpeta PRIVADA private, defensa adicional |

Ejemplo con la instalación anterior:

    /home/CUENTA/manillas-private/src/Core.php
    /home/CUENTA/manillas-private/src/OriginalImages.php
    /home/CUENTA/manillas-private/bin/verify-original-images.php
    /home/CUENTA/manillas-private/private/qr-originals/00003.png
    /home/CUENTA/manillas-private/private/qr-originals/manifest.json
    /home/CUENTA/public_html/evento/api/index.php

La carpeta de imágenes debe quedar fuera del DocumentRoot. La API rechaza una raíz de imágenes dentro del DocumentRoot cuando el servidor lo informa. La regla Require all denied es una defensa adicional, no sustituye la ubicación privada.

## Instalación de la API

1. Respaldar los PHP existentes y resolver pendientes de la APK antes de actualizar cuando sea posible.
2. Subir todos los PNG sin editarlos, convertirlos, recortarlos ni regenerarlos. Subir manifest.json después de completar las imágenes.
3. Subir primero OriginalImages.php y después Core.php al directorio privado src. Subir el verificador privado bin.
4. Conservar config.php, usuarios, base de datos, IPs y claves actuales. No reemplazarlo con config.example.php.
5. Si las imágenes están en private/qr-originals debajo de la raíz privada, no hace falta añadir configuración. Para otra ubicación privada, agregar en config.php la clave original_qr_directory con su ruta absoluta.
6. Ejecutar la verificación de las imágenes contra la base REAL:

    php /home/CUENTA/manillas-private/bin/verify-original-images.php

Debe informar que las imágenes coinciden con los QR de las manillas. Compara mayúsculas/minúsculas, SHA-256 y dimensiones, sin modificar la base ni estados. Si falla, revisar el lote y la relación existente: no se reasigna un QR automáticamente.

Si no existe SSH, usar el terminal o un cron temporal del hosting para ejecutar el mismo script, guardando su salida en un archivo privado y retirando luego ese cron. No publicar un verificador por HTTP.

7. Actualizar api/index.php público. Conservar MANILLAS_ROOT o la ruta privada $privateRoot si se personalizó. Mantener las reglas .htaccess de IP/HTTPS existentes.
8. Comprobar el acceso autenticado antes de utilizar validación manual en el evento.

No hay migración SQL ni reimportación obligatoria. La asociación imagen/número y QR decodificado se conserva en un manifiesto privado; cada descarga se compara con la relación que ya existe en MySQL.

## Cómo se verificaron los originales

Se decodificaron los 1.000 PNG proporcionados y se compararon con el CSV del lote, sin normalizar sus QR. La copia normalizada examples/manillas-originales.csv conserva las mismas 1.000 relaciones que codigos QR/manillas.csv; solo cambia la cabecera al formato number,qr.

El manifiesto incluye QR decodificado, SHA-256, ancho, alto y longitud de cada PNG. Los archivos fueron copiados byte a byte. El servidor comprueba ese QR contra la base y la huella contra el archivo antes de servirlo. La APK comprueba la huella y las dimensiones antes de mostrarlo y habilitar el botón.

Para 00003:

    Contenido: 7D4AhZ
    PNG: 580 × 580, 570 bytes
    SHA-256: 0961498e9480fb686a18c56636655aadffbc67ca8252fa270f7366df29bce17d

No se cambia su codificación ni máscara.

Para repetir la verificación local:

    .\Verify-OriginalImages.ps1

La herramienta de decodificación y su biblioteca están en tools/, fuera de la APK. No queda un generador de QR en la aplicación.

## Instalar APK como actualización

Instalar SHELIAK-pruebas-v1.2.apk sobre la aplicación existente, sin desinstalar ni borrar almacenamiento. La firma, aplicación com.umbral.event y aumento versionCode 2 a 3 se verifican en compatibilidad-apk.json. La APK es de pruebas.

Se conservan Keystore, preferencias cifradas, solicitudes pendientes, UUID, usuario y origen. No se reenvían pendientes a otra API. Una operación manual ya registrada devuelve su resultado original aunque luego falte la imagen. Una solicitud manual antigua que nunca se registró y no contiene huella de imagen se rechaza sin autorizar: realizar una consulta nueva con PNG original.

Se mantienen cámara, comprador/cédula enmascarada, colores, sonidos, historial, auditoría, transacciones e idempotencia. No se modifican los archivos del panel web ni sus permisos de entrega o temas.

## Acceso a la imagen

GET api/index.php?r=qr-image&number=00003 devuelve image/png solamente con sesión vigente de operador/administrador, HTTPS e IP permitida. La autorización viaja en el encabezado Authorization: Bearer, nunca en la URL.

Abrir esa URL directamente sin encabezado no sirve como prueba de acceso: debe rechazarse. No existe un enlace público a la carpeta de PNG. Los parámetros file o path no se utilizan. Se valida exactamente el número de cinco dígitos y se construye su nombre internamente.

La descarga y la consulta de metadatos no registran un movimiento. Solo la confirmación explícita Validar entrada/salida solicita el cambio transaccional de estado.

## Pendiente en el entorno real

No había Android ni emulador conectado. Se verificaron compilación, firma, lógica, imágenes, API y estructura de los layouts. Quedan pendientes la instalación física, el renderizado real en pantallas pequeñas, la interacción de cámara/sonidos y la prueba contra el hosting desplegado con datos móviles/VPN. El protocolo está en APK-1.2-PRUEBAS.md.
