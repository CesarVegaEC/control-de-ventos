# Actualización APK 1.1 · Cámara y validación por número

Documento histórico de la versión 1.1. La versión actual usa PNG originales; consultar ACTUALIZACION-APK-1.2.md y APK-1.2-PRUEBAS.md.

## Entregables

- dist/SHELIAK-pruebas-v1.1.apk: instalador nuevo de pruebas; mismo contenido que dist/Umbral-pruebas.apk.
- dist/SHELIAK-api-validacion.zip: los dos archivos PHP a actualizar, con esta guía y el contrato de API.
- android/: código actualizado, incluida la generación de QR con ZXing 3.5.4, su licencia y checksum.
- docs/test-results.json y docs/android-client-results.txt: resultados reproducibles.
- docs/compatibilidad-apk.json: identificación y firma de las dos versiones.
- dist/Umbral-v1-respaldo.apk: copia local de la versión previa para recuperación técnica; no se instala automáticamente.

## Orden de despliegue

1. Resolver solicitudes pendientes de la APK anterior antes de actualizar, especialmente si usaba una API distinta.
2. Respaldar los dos archivos PHP existentes.
3. Subir server/src/Core.php al directorio PRIVADO src de la instalación. Por ejemplo: /home/CUENTA/manillas-private/src/Core.php.
4. Sustituir server/public/api/index.php en la carpeta PÚBLICA api del dominio api3.supplytechnologyec.com.
5. Conservar config.php, credenciales, base existente y reglas .htaccess. Si se fijó manualmente $privateRoot en index.php, conservar esa ruta; si se usa MANILLAS_ROOT, mantener su configuración.
6. No ejecutar de nuevo 001_initial.sql. No hay migración adicional: los eventos manuales utilizan columnas existentes.
7. Instalar la APK nueva como actualización de la aplicación anterior. No desinstalar ni borrar datos.
8. Confirmar acceso por HTTPS y desde IP autorizada; iniciar sesión en la APK con usuario y contraseña. Ya no existe campo de URL.

La URL fija es https://api3.supplytechnologyec.com/api/index.php. No se desactiva la validación de certificado ni se permiten HTTP o redirecciones. La API continúa exigiendo IP autorizada antes de la lógica de aplicación, según la configuración Apache del hosting.

El paquete PHP no incluye archivos del panel web, sus estilos, theme.js ni app.js. Conserva SHELIAK-EVENTOS, RSV fiestas de Quito, Supplytechnologyec, temas claro/oscuro y entrega por casillas para operadores y administradores.

## Compatibilidad de actualización

La aplicación sigue siendo com.umbral.event. versionCode pasa de 1 a 2, versionName de 1.0 a 1.1, y mantiene Android mínimo 23. Se verificó la misma huella SHA-256 del certificado:

    1ccefe2bd396481527a044d46c14a7964aba3c8a9a3fb6e9c3abf01167ebedac

La clave/alias de Android Keystore y las preferencias cifradas se conservan. La compatibilidad de paquete, versión y firma fue comprobada con apksigner/aapt. No se pudo efectuar una instalación física porque no hay un Android o emulador conectado. Si la aplicación instalada se firmó por fuera de este proyecto con otra clave, se debe compilar con aquella clave para actualizarla conservando datos.

## Operación

En la pantalla principal: encabezado, usuario/perfil, punto, modo, cámara, última manilla, comprador con cédula enmascarada y Aceptar y escanear siguiente.

Un QR pausa la lectura antes de enviar la solicitud. Un movimiento confirmado muestra verde y un tono de confirmación. Un rechazo muestra rojo, tono de error, mensaje del servidor e historial de Hora / Punto-motivo / Operador. Los horarios son UTC. El historial anterior se puede consultar por páginas.

Si el mismo QR continúa frente a la cámara después de aceptar, debe retirarse antes de volver a validarlo. Un QR distinto puede leerse de inmediato.

Aceptar y escanear siguiente no realiza peticiones ni registra otro movimiento: solo reconoce el resultado, guarda esa aceptación y reactiva la lectura. Mientras haya una solicitud pendiente, ese botón queda deshabilitado.

Validación por número está disponible para operador y administrador. Introducir exactamente cinco dígitos, consultar y revisar el QR original reconstruido, número y comprador. Solo Validar entrada/salida envía el movimiento. El QR generado es una ayuda visual y puede diferir de un impreso dañado según su codificación; no demuestra por sí solo una coincidencia.

El desbloqueo administrativo sigue siendo independiente: requiere perfil administrador, cédula correcta y motivo obligatorio.

## Cortes de conexión y pendientes

Las operaciones nuevas guardan cifrados UUID, cuerpo, usuario y URL de origen antes de enviarse. Si falta confirmación, se muestra Sin confirmación del servidor y no se autoriza el paso. Reintentar conserva el mismo UUID y origen. No hay envío automático al abrir la aplicación.

Al actualizar, las solicitudes antiguas heredan su origen de la URL que guardaba la versión anterior. Si ese origen no coincide exactamente con la nueva API fija, la aplicación mantiene la operación cifrada y bloquea su envío a la nueva API. Si el origen no estaba registrado, también se bloquea. No se inventa un origen ni se descarta la operación.

Para resolver una pendiente de otra API, un técnico debe revisar su UUID y el servidor original. Se incluye la APK anterior, de igual firma. En dispositivos de pruebas con depuración habilitada, ADB permite intentar volver a la versión debug anterior conservando datos:

    adb install -r -d dist/Umbral-v1-respaldo.apk

La opción -d permite retroceso de versión en paquetes depurables; confirmar el resultado en el teléfono. Usar la versión anterior para consultar/reintentar en el origen original y resolver la pendiente, y luego actualizar de nuevo:

    adb install -r dist/SHELIAK-pruebas-v1.1.apk

No usar desinstalación ni limpieza de almacenamiento para este procedimiento. No se ha ejecutado la recuperación física en este entorno; si el dispositivo impide el retroceso, conservar los datos y solicitar revisión técnica. La copia anterior se encuentra localmente en dist/; el ZIP de código incluye la versión actual y la evidencia de firma, no duplica esa APK de respaldo.

## Referencias

- [Firma y actualización de aplicaciones Android](https://developer.android.com/studio/publish/app-signing).
- [CameraX y cierre de ImageProxy](https://developer.android.com/media/camera/camerax/analyze).
- [ZXing QRCodeWriter](https://github.com/zxing/zxing/blob/zxing-3.5.4/core/src/main/java/com/google/zxing/qrcode/QRCodeWriter.java).
