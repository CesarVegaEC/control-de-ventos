# Contrato de API

Base fija en la APK: https://api3.supplytechnologyec.com/api/index.php. El panel conserva su API relativa en el mismo origen. Selección de endpoint por parámetro r, por ejemplo ?r=move. Todas las rutas, incluso login, requieren IP pública autorizada y HTTPS. Sin CORS abierto y sin sesiones de cookies.

Autenticación: Authorization: Bearer TOKEN. El token se emite al iniciar sesión, caduca a las 12 horas y se revoca al cerrar o desactivar la cuenta. El perfil y estado de la cuenta se leen de la base en cada petición.

POST exige Content-Type: application/json. Para cada mutación de negocio, enviar Idempotency-Key con un UUID v4 nuevo. Un reintento usa exactamente el mismo UUID, usuario, ruta y datos. Se normaliza el orden de las propiedades del objeto para comparar contenido. Nunca reutilizar un UUID para otra operación.

## Rutas y permisos

| Método | r | Perfil | Datos / comportamiento |
| --- | --- | --- | --- |
| POST | login | IP autorizada | username, password; devuelve token y user |
| POST | logout | autenticado | objeto vacío; revoca el token actual |
| GET | me | operador/admin | usuario vigente y perfil |
| GET | checkpoints | operador/admin | puntos activos: id, name |
| POST | move | operador/admin | qr, checkpoint_id numérico, mode: entry o exit |
| GET | validation-band&number=00001 | operador/admin | Band con QR original, metadatos original_image, comprador enmascarado e historial limitado; sin cambios |
| GET | validation-history&number=00001 | operador/admin | Solo time, point_reason y operator; páginas de 50, cursor next_before |
| POST | move-number | operador/admin | number, image_sha256, checkpoint_id y mode; exige imagen original íntegra para una operación nueva |
| GET | qr-image&number=00003 | operador/admin | PNG original binario con sesión por encabezado, IP autorizada y HTTPS |
| GET | available-bands | operador/admin | numbers: hasta 15 números sin asignar, de menor a mayor, como cadenas de cinco dígitos |
| GET | band&number=00001 | admin | busca por número impreso; devuelve estado y cédula enmascarada |
| GET | history&number=00001 | admin | últimos 100 eventos; next_before para paginación |
| POST | unlock | admin | number, identity, reason obligatorio, checkpoint_id numérico |
| POST | assign | operador/admin | identity, name y numbers: lista de cadenas de cinco dígitos |
| POST | import | admin | csv: contenido UTF-8 completo con 1.000 filas |
| GET | stats | admin | total, assigned, inside |
| GET | users | admin | lista sin hashes de contraseñas |
| POST | users/create | admin | username, name, password de 12-72 caracteres, role: admin/operator |
| POST | users/status | admin | user_id numérico y active booleano; revoca sesiones, no permite desactivar la propia cuenta |

Todas las rutas POST de la tabla salvo login/logout exigen UUID v4. Un error de permisos ocurre antes de ejecutar la mutación. Para history, usar parámetro before con next_before para consultar eventos anteriores. No enviar el cursor como número de manilla.

## Formatos

Asignación:

    {"identity":"0012345678","name":"Comprador","numbers":["00001","00002"]}

Ingreso:

    {"qr":"Aa0001","checkpoint_id":1,"mode":"entry"}

Desbloqueo:

    {"number":"00001","identity":"0012345678","reason":"Identidad verificada presencialmente","checkpoint_id":1}

number debe ser CADENA de cinco dígitos. QR: cadena de 1 a 6 caracteres ASCII A-Z, a-z, 0-9; no se recorta, normaliza ni cambia de mayúsculas. La cédula también es cadena, sin espacios, de 6 a 20 dígitos. La clave privada del servidor calcula su HMAC; no se almacena la cédula completa.

CSV:

    number,qr
    00001,Aa0001
    00002,aa0001

Ese fragmento solo ilustra el formato. El archivo completo debe tener exactamente 1.000 registros, sin filas vacías, duplicados, columnas extra, espacios añadidos o QR de más de seis caracteres. Se permite BOM UTF-8. El lote completo se valida en memoria antes de insertar; la transacción es todo o nada.

## Respuestas de movimiento

Los resultados de negocio usan HTTP 200 y estos códigos. No autorizar por el mero código HTTP.

| code | Mensaje / significado | approved |
| --- | --- | --- |
| ENTRY_OK | Ingreso autorizado; ahora Dentro | true |
| EXIT_OK | Salida registrada; ahora Fuera | true |
| ALREADY_INSIDE | Ya está dentro; entered_at y entered_checkpoint del ingreso vigente | false |
| ALREADY_OUTSIDE | Ya consta fuera; state=outside | false |
| UNKNOWN_QR | QR desconocido | false |
| UNASSIGNED | Manilla sin asignar | false |

Una respuesta confirmada incluye operation_id igual al UUID enviado. El tiempo del ingreso registrado procede de MySQL y está en UTC. ENTRY_OK solo es posible con manilla asignada que esté Fuera. EXIT_OK solo cambia una manilla asignada que esté Dentro.

UNLOCK_OK representa un desbloqueo administrativo, no una entrada autorizada. Se cotejan cédula y estado bajo bloqueo. IDENTITY_MISMATCH no cambia el estado y queda auditado; motivo vacío devuelve 422. El desbloqueo conserva el ingreso original en audit y limpia el ingreso vigente de wristbands.

## Concurrencia e idempotencia

La API crea o bloquea la operación por UUID y después bloquea la fila de manilla con SELECT FOR UPDATE. Actualización, auditoría y JSON de respuesta se confirman en una sola transacción InnoDB. Una lectura simultánea espera y comprueba el estado actualizado. Un reintento del mismo UUID recibe el JSON y estado HTTP original, incluso después de otros movimientos. No representa un movimiento nuevo.

Un mismo UUID con otro usuario, ruta o datos produce HTTP 409 IDEMPOTENCY_CONFLICT. Las operaciones no se purgan durante el evento. Los bloqueos temporales o deadlocks de InnoDB se reintentan hasta tres veces en el servidor; si no se confirma, la respuesta es 503 y el cliente conserva el UUID.

Cada entrega múltiple bloquea manillas en orden de número y comprueba todas antes de insertar comprador y asignar. Una manilla entregada no puede reasignarse mediante esta API. El lote inicial se serializa mediante system_settings para impedir importaciones paralelas.

## Errores y conectividad

- 400 INVALID_JSON: cuerpo inválido.
- 401 UNAUTHENTICATED/BAD_LOGIN: falta de sesión o credenciales inválidas.
- 403 IP_DENIED/FORBIDDEN/HTTPS_REQUIRED: IP, perfil o transporte no permitido. Apache puede devolver un 403 propio sin JSON antes de PHP.
- 409: conflicto de asignación, importación repetida, usuario existente o UUID con otro contenido.
- 422: entrada inválida. La validación previa no ejecuta movimientos.
- 429 RATE_LIMIT: 30 intentos fallidos por cuenta o IP en ventana de 15 minutos.
- 503 SERVER_ERROR: Sin confirmación del servidor. El cuerpo no revela información interna.

Un timeout, respuesta truncada, JSON inválido, certificado rechazado o falta de operation_id coincidente se trata como falta de confirmación. La APK no autoriza el paso y conserva el UUID y cuerpo cifrados hasta poder reintentar. Un rechazo definitivo de validación 400/413/415/422 se muestra y no autoriza el paso. Una sesión vencida permite renovar credenciales del MISMO usuario y reenviar su solicitud pendiente.

El panel conserva operaciones pendientes en sessionStorage durante la sesión de esa pestaña, junto a la cuenta propietaria. No cerrar esa pestaña mientras quede una operación pendiente. La APK usa Android Keystore y almacenamiento persistente cifrado para soportar cierres y reinicios. Ningún cliente autoriza movimientos por una cola sin conexión.

## Ampliación de validación APK 1.1

GET validation-band exige cinco dígitos exactos y devuelve el QR almacenado, sin recortarlo, cambiar mayúsculas o calcularlo a partir del número. No cambia estado ni genera operaciones/auditoría de movimiento. UNKNOWN_NUMBER devuelve 404. Las manillas sin asignar pueden consultarse, pero su validación de movimiento devuelve UNASSIGNED.

POST move-number recibe, por ejemplo:

    {"number":"00001","checkpoint_id":1,"mode":"entry"}

El servidor localiza y bloquea esa manilla por número, y aplica la misma máquina de estados que move por QR. La ruta identifica el origen manual: no se acepta un parámetro para forzar ingreso o desbloquear. El registro usa event=entry_number/exit_number y reason="Validación por número", con los campos existentes de actor, UTC, punto y estados. No se necesita migración.

move y move-number devuelven band con nombre y cédula enmascarada, y history con hasta 50 registros de tres campos: time (HH:MM:SS UTC), point_reason y operator. next_before permite leer el resto por validation-history. Esta proyección no incluye IP, cédula completa, hash de identidad, claves ni tokens. Se ocultan secuencias numéricas de seis o más dígitos en los motivos libres para evitar divulgar cédulas escritas allí.

Los rechazos también se auditan y se incluyen en el historial limitado. El JSON con datos e historial se guarda en la transacción de la operación para que un reintento conserve el resultado original. Una operación anterior a esta versión puede devolver su JSON antiguo, sin los nuevos campos, porque no se reescribe la evidencia histórica.

El historial administrativo history y los endpoints band, unlock, stats, import y gestión de usuarios conservan sus permisos de administrador. La entrega por assign y la lista available-bands siguen disponibles para operador y administrador.

## Versión 1.2: PNG original privado

validation-band añade original_image: available, sha256, width y height. Si falta el archivo, se altera o el QR decodificado del manifiesto no coincide exactamente con el QR de MySQL, available=false y mensaje «Imagen original del QR no disponible».

GET qr-image&number=00003 devuelve los bytes originales con Content-Type image/png, Content-Length, X-Original-QR-SHA256 y Cache-Control private/no-store. Conserva autenticación por Authorization, IP y HTTPS. No utiliza tokens en URL, rutas ni nombres enviados por el cliente. La carpeta está fuera del DocumentRoot y la consulta no crea movimientos.

Para una validación manual nueva se envía la huella de la imagen cargada:

    {"number":"00003","image_sha256":"0961498e9480fb686a18c56636655aadffbc67ca8252fa270f7366df29bce17d","checkpoint_id":1,"mode":"entry"}

La API comprueba el archivo y su asociación dentro de la operación transaccional. Si no existe o la huella no coincide, responde ORIGINAL_IMAGE_UNAVAILABLE con approved=false sin cambiar el estado. No se regenera ningún PNG.

La huella es una comprobación de integridad, no una credencial ni prueba autónoma de que una persona comparó la imagen. La APK exige los bytes y un bitmap válido para habilitar el botón de validación.

Los reintentos consultan primero el registro de idempotencia: si la operación ya fue confirmada, devuelven el JSON original aun cuando la imagen deje de estar disponible después. No se modifica el cuerpo de un pendiente antiguo para añadir una huella nueva.

El manifiesto se genera al decodificar los originales fuera del hosting, y el verificador privado compara cada QR decodificado con la base real y cada huella con el archivo. PHP no necesita librerías de regeneración, servicios externos o GD para servir el PNG.
