# APK 1.2 · Pruebas realizadas y pendientes

Fecha: 1 de diciembre de 2026.

## PNG original de 00003 — ejecutado

Se leyó y decodificó el archivo proporcionado 00003.png, que contiene exactamente 7D4AhZ. Mide 580 × 580, pesa 570 bytes y tiene SHA-256:

    0961498e9480fb686a18c56636655aadffbc67ca8252fa270f7366df29bce17d

La respuesta del endpoint autenticado fue comparada byte a byte con ese archivo y resultó idéntica. También se inspeccionó visualmente el PNG servido en la prueba local. No se recodificó ni recortó la imagen.

La prueba del cliente utiliza esos mismos bytes, comprueba dimensiones y huella, y rechaza archivos distintos. La presentación en un Android real sigue pendiente: no se presenta como una captura de pantalla de la APK.

## Lote completo y asociación con MySQL — ejecutado

Los 1.000 PNG se decodificaron con ZXing 3.5.4 y se compararon con el CSV del lote, respetando mayúsculas y minúsculas. Se generó un manifiesto privado y se copiaron sin modificar bytes.

La relación CSV normalizada coincide con el archivo original entregado. La suite importó ese lote REAL en su base temporal de MySQL y el verificador de hosting confirmó los 1.000 pares imagen/QR contra la base. La base de producción no se consultó: su verificación se ejecutará al instalar el paquete.

Resultado: original-images-results.txt.

## API y seguridad de imágenes — ejecutado

36 grupos de integración aprobados en MySQL 8.4.13, PHP 8.4.24 y dos procesos HTTP independientes. Resultado: test-results.json.

Además de los flujos anteriores, se comprobó:

- Imagen 00003 idéntica al original, dimensiones, huella y Cache-Control privado/no-store.
- Consultas de metadatos e imagen sin cambios de estado, operaciones o auditoría de movimientos.
- Sesión obligatoria; acceso correcto de operador y administrador; token por URL ignorado.
- Conexión de origen 127.0.0.2 rechazada por IP, frente a 127.0.0.1 permitida.
- Cuenta desactivada sin acceso a imágenes.
- Cinco dígitos exactos; rechazo de rutas, extensión en el número y número inexistente.
- Parámetros file/path ignorados, sin exposición de la carpeta privada por una URL estática.
- Imagen ausente con el mensaje exacto «Imagen original del QR no disponible».
- PNG alterado y contenido de base cambiado solo en mayúsculas rechazados.
- Movimiento manual sin huella, con huella nula o incorrecta rechazado, sin cambio de estado.
- Reintento de una operación ya confirmada devuelve el resultado original aunque el PNG se retire después.
- Verificador privado de los 1.000 PNG frente a la base.

Se mantienen pruebas de importación, entrega por operador, cédula enmascarada, QR desconocido/sin asignar, entrada/salida, varios ciclos, concurrencia, rollback al fallar auditoría, permisos administrativos y reintentos tras pérdida de respuesta.

La suite usa loopback y simula la marca HTTPS para alcanzar la lógica PHP. El filtro por IP probado es la defensa PHP con origen local real. No se ha comprobado el nuevo despliegue público, el certificado en Android ni Apache antes de PHP en el hosting.

## Imagen ausente o descarga fallida — ejecutado y límites

39 comprobaciones del código Java del cliente aprobadas. Resultado: android-client-results.txt.

Se probó con el PNG real de 00003: archivo íntegro, archivo ausente/vacío, truncado, imagen de otra manilla, hash distinto, dimensiones distintas y número sin ceros. La misma función que habilita la confirmación manual rechaza los casos sin imagen íntegra o sin bitmap decodificado.

La APK solo asigna la evidencia de imagen después de descargar, verificar y decodificar. Un fallo HTTP, certificado, conexión, tipo de contenido, integridad o bitmap mantiene el botón deshabilitado y muestra el mensaje de imagen no disponible. Esta ruta se revisó y compiló; la interacción de descarga fallida en un teléfono real queda pendiente.

También se comprobaron los estados de captura, pausa, Sin confirmación del servidor, bloqueo de aceptar durante una pendiente, origen de pendientes y aprobación coherente con ruta/modo.

## Etiquetas y combos en la misma fila — comprobación estructural ejecutada

Los recursos compilados declaran dos filas horizontales: Punto de acceso con su Spinner y Modo con su Spinner. Cada selector tiene ancho 0 y peso 1 para ocupar el espacio restante; los valores pueden crecer en altura.

Con pantalla de 320, 360 y 480 dp, el cálculo de ancho deja 174, 214 y 334 dp a la derecha del rótulo. La revisión real de distribución, fuentes grandes y nombres largos en Android queda pendiente.

## Título y botón — comprobación estructural ejecutada

El título tiene exactamente dos TextView de una línea, con los textos Sheliak-Eventos RSV y Fiestas de Quito. El ajuste a la anchura evita ellipsis. No hay altura fija que recorte esas líneas.

Solo Aceptar y escanear siguiente pasa de 52 a 104 dp, con texto centrado y ajuste al ancho. Los demás botones conservan su altura.

Evidencia de las comprobaciones estructurales: layout-original-image-results.txt. No se confunden con una prueba de renderizado nativo.

## Aceptar sin duplicar — ejecutado en lógica/servidor

La aceptación del resultado no llama a request ni begin. La máquina de estados solo vuelve a permitir la cámara después de reconocer el resultado y bloquea el reconocimiento durante una operación pendiente.

El lector bloquea el mismo QR que continúa en el encuadre hasta retirarlo; otro QR puede leerse inmediatamente. La validación manual también guarda su QR original para aplicar ese bloqueo al volver a la cámara.

La API mantiene transacciones, exclusión de dos aprobaciones simultáneas e idempotencia. Las pruebas incluyen dos operadores entregando, dos teléfonos lógicos ingresando y concurrencia entre escaneo y validación por número. La comprobación con cámara física requiere dispositivo.

## Compilación y compatibilidad — ejecutado

assembleDebug y lintDebug aprobados. Aplicación com.umbral.event, versionName 1.2, versionCode 3, Android mínimo 23. Se compara su certificado con la APK 1.1 entregada previamente y se verifica su firma. Evidencia: compatibilidad-apk.json y apk-signature.txt.

ADB no detectó teléfonos o emuladores conectados. La instalación como actualización se verifica por paquete, versión y firma; no mediante instalación física en esta sesión.

## Panel web — conservado

Los SHA-256 de index.html, app.js, style.css y theme.js se comparan con los del inicio de esta tarea. No se modifican: continúan la marca, los temas y las entregas por casillas para operadores y administradores.

## Pruebas pendientes en teléfono y hosting

1. Actualizar el hosting, ejecutar el verificador contra la base real y comprobar HTTPS/IP antes de PHP.
2. Instalar sobre la APK 1.1 sin borrar datos; verificar sesión, Keystore y recuperación de pendientes.
3. Confirmar título completo en dos líneas, controles horizontales y botón de 104 dp en pantallas pequeñas, fuentes ampliadas y puntos con nombres largos.
4. Buscar 00003: comparar visualmente con el PNG original del lote. Revisar proporciones, márgenes y ausencia de recortes.
5. Retirar temporalmente un PNG de un entorno de pruebas: mensaje exacto y botón de validar deshabilitado. Restaurar y reintentar.
6. Cortar la descarga, expirar sesión y quitar VPN: sin imagen ni confirmación visual habilitada. No simular esto eliminando imágenes del evento en uso.
7. Validar Entrada/Salida, observar colores y oír los tonos. Revisar Hora / Punto-motivo / Operador.
8. Mantener el mismo QR frente a la cámara después de aceptar, tanto tras escaneo como tras validación manual: no debe reenviar por el simple reconocimiento.
9. Verificar dos teléfonos simultáneos y reintento tras pérdida de respuesta con la misma operación.
10. Comprobar que una URL de imagen sin Authorization y un acceso directo al origen no permitan obtener PNG privados.

Estas pruebas físicas y el despliegue público no se presentan como completados.
