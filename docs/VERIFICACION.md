# Verificación y pruebas de campo

## API y base MySQL — ejecutado

El 1 de diciembre de 2026 se aprobaron 36 grupos de pruebas en MySQL 8.4.13 (distribución 8.4.13.1) mediante PHP 8.4.24, Node y dos procesos HTTP PHP independientes sobre una base exclusiva de pruebas. La suite crea un nombre de base aleatorio y la elimina al terminar. No usa ni modifica una base de producción.

Resultado procesable: test-results.json. La verificación actual de PNG originales, permisos y layouts está en APK-1.2-PRUEBAS.md; los apartados de APK 1.1 se conservan como historial. Una ejecución anterior del sistema, antes de esta ampliación, aprobó 17 grupos en MariaDB 11.4.5; está en test-results-mariadb.json.

Se comprobó:

1. Cuentas individuales, login inválido y falta de token.
2. Rechazo HTTP de login y consulta desde una conexión real con IP local de origen 127.0.0.2, frente a 127.0.0.1 autorizada. Rechazo de X-Forwarded-For falsificado en la puerta de seguridad y exigencia de HTTPS.
3. CSV con última fila duplicada, número sin ceros o QR demasiado largo: cero filas guardadas.
4. Importación de 1.000 manillas; 00001 sigue siendo texto y Aa0001/aa0001 son distintos.
5. Perfil operador con acceso a disponibilidad y entrega; sin permisos de importación, consulta administrativa, desbloqueo, estadísticas o usuarios.
6. Entrega múltiple por operador, auditoría con su usuario individual, reintento idempotente, rechazo de doble asignación y ausencia de asignación parcial.
7. QR desconocido, QR con mayúsculas diferentes y manilla sin asignar.
8. Reingreso sin salida con hora/punto; salida repetida que devuelve Fuera.
9. Tres ciclos completos de entrada y salida.
10. Dos conexiones concurrentes sobre la misma fila bloqueada: una ENTRY_OK y una ALREADY_INSIDE.
11. En MySQL, corte del socket de respuesta antes de consumir su cuerpo y reintento con el mismo UUID: aprobación original sin duplicación. También se rechaza UUID reutilizado por otro usuario o con otro contenido.
12. Dos solicitudes simultáneas con el mismo UUID: un solo registro de auditoría y el mismo resultado.
13. Fallo de auditoría inyectado mediante trigger: rollback de estado y operación. Al restaurar auditoría, reintentar el mismo UUID funciona.
14. Cédula incorrecta y motivo vacío no desbloquean; cédula correcta sí, y permite un nuevo ingreso.
15. Historial con administrador, fecha/hora, punto, motivo, estados y rechazo previo, sin cédula completa.
16. Asignación concurrente por dos operadores: una entrega aprobada.
17. Logout revoca ese token y deja vigente el de otra cuenta.

18. Creación de cuenta desde la API, reintento idempotente de creación y revocación de su token al desactivarla; no permite desactivar la propia cuenta.

19. Consulta de las primeras 15 manillas sin asignar, ordenadas, conservando ceros; permisos de operador/administrador y filtro IP.
20. Después de una entrega se excluyen las asignadas y se completa la lista con las siguientes disponibles.
21. La lista conserva huecos disponibles y muestra correctamente menos de 15 números o ninguno cuando se agota el lote.

Los ocho grupos nuevos y las comprobaciones del cliente están detallados en [APK-PRUEBAS.md](APK-PRUEBAS.md). El historial limitado para operador es independiente del historial administrativo.

El router tests/fixture-router.php simula HTTPS exclusivamente en loopback para alcanzar la lógica de la API. No verifica TLS público ni interpreta las reglas .htaccess. No debe desplegarse. La prueba local por IP valida la defensa PHP; el filtro de Apache ANTES de PHP requiere la verificación del hosting descrita abajo.

## APK Android — compilación ejecutada

assembleDebug y lintDebug finalizados correctamente. APK debug firmada en dist/Umbral-pruebas.apk. CameraX y el modelo QR están incluidos; la lectura no depende de descargar un modelo en el evento. Las operaciones siempre requieren conexión a la API.

La versión 1.1 integra la cámara en la pantalla principal, fija la API y agrega Validación por número. Se deshabilita tráfico HTTP, copia de seguridad de preferencias y transferencia de sesión a otro dispositivo. Tokens, contexto de lectura y solicitudes pendientes usan cifrado AES-GCM con Android Keystore. Punto y modo se fijan antes de abrir la cámara para conservar el contexto de esa lectura si cambia la orientación o se recrea la actividad.

Android Lint no encontró errores; conserva advertencias de internacionalización para textos en español. Se entrega el informe en dist/lint-results-debug.html. No había un Android/emulador conectado para verificar instalación, permisos y lectura de cámara. Estas pruebas permanecen pendientes.

## Panel adaptable — comprobación disponible

JavaScript pasó la comprobación sintáctica y los endpoints usados por sus formularios se ejercitaron en la suite. CSS incluye distribución para escritorio y móvil, formularios etiquetados y mensajes accesibles. La herramienta de navegador devolvió acceso denegado; no se completaron pruebas visuales ni interacciones del navegador. Revisar con navegadores reales antes del evento, especialmente a 360 px, 768 px y escritorio.

## Repetir integración local

Requiere PHP con pdo_mysql, Node y un motor MySQL temporal escuchando en loopback. La fixture usa root sin contraseña en el puerto 33317 por defecto, solo para una instancia desechable de pruebas. No ejecutar frente a producción. Se puede cambiar el puerto con MANILLAS_TEST_PORT.

En este equipo hay motores portátiles bajo .tools/. Test.ps1 inicia una instancia de MySQL de pruebas en 127.0.0.1:33318, ejecuta la suite y la detiene. No instala servicios.

Desde esta carpeta:

    .\Test.ps1

Para un entorno de pruebas ya iniciado:

    $env:PHP_BIN='RUTA\php.exe'
    $env:PHP_EXT='RUTA\ext'
    $env:MANILLAS_TEST_PORT='33318'
    node tests/integration.mjs

Si PHP ya tiene pdo_mysql habilitado en su php.ini, omitir PHP_EXT. Se reservan los puertos loopback 8871/8872 para dos servidores PHP. La suite comprueba concurrencia manteniendo un bloqueo de fila mientras envía las dos peticiones, para asegurar que ambas compitan por el mismo estado.

## Hosting, HTTPS e IP pública — pendiente

El usuario indicó que todavía no dispone del hosting, IP fija ni Android para esta prueba. Preparación y resultados a registrar:

| Comprobación | Procedimiento | Resultado exigido |
| --- | --- | --- |
| Certificado | Abrir dominio en navegador y APK | Certificado y cadena válidos; nada de excepciones TLS |
| HTTP | Pedir una ruta API por http | Rechazo sin ejecutar lógica de aplicación |
| IP autorizada | Navegador desde oficina autorizada y Android por datos/VPN | Login correcto, IP de salida coincide con gateway |
| IP no autorizada | Desactivar VPN, pedir login y me | 403 antes de PHP; no aumenta login_limits ni crea token |
| Cabecera falsificada | Repetir desde IP bloqueada con X-Forwarded-For autorizado | 403 |
| Ruta inexistente | Pedir /api/no-existe desde IP bloqueada | 403 antes de PHP |
| Origen con proxy | Petición directa al origen con Host correcto, tanto IPv4 como IPv6 | Rechazo de firewall o regla de peer, aun falsificando cabeceras |
| Proxy permitido | Cliente autorizado a través del proxy real | %a muestra cliente; %{c}a muestra proxy; se permite |
| Datos móviles | Wi-Fi desactivado, VPN activa, login y movimientos | Solicitudes salen por IP fija permitida |

El administrador del hosting debe revisar logs de autorización y PHP-FPM para probar que el 403 de IP ocurre antes del handler. No sustituir esta evidencia por un 403 generado por PHP. Se pueden registrar ambas IPs con un LogFormat de Apache que contenga %a (cliente normalizado) y %{c}a (peer real). Evitar logs de cuerpos o Authorization.

## Evento en dos Android — pendiente

Usar un lote de ensayo y cuentas separadas en un entorno de preproducción:

1. Importar el CSV de ejemplo desde el panel; entregar 00001 y 00002 al mismo comprador. Verificar rechazo al repetir 00001. Buscar por número sin leer QR.
2. Android A como operador, punto Principal, Entrada: Aa0001 debe aprobar. Segundo intento debe decir «Ya está dentro» con la hora y punto reales.
3. Cambiar a Salida, escanear, volver a Entrada. Repetir al menos tres veces. Otra salida cuando está Fuera debe mantener Fuera.
4. Android A y B como operadores diferentes: escanear simultáneamente una manilla Fuera. Solo uno aprueba; el otro muestra el ingreso confirmado.
5. Cortar conectividad después de enviar un movimiento y antes de recibir su resultado (p. ej. proxy de pruebas que descarte esa respuesta). La APK debe mostrar «Sin confirmación del servidor» y no autorizar. Restablecer VPN y usar «Reintentar la misma operación»: un solo movimiento y misma respuesta. Reiniciar la app antes de reintentar para comprobar persistencia.
6. Con QR dañado, administrador busca el número impreso. Probar cédula incorrecta, motivo vacío y cédula correcta con motivo. Solo el último desbloquea. Reingresar después.
7. Revisar historial: ingreso original, intentos, salida administrativa, autor, UTC, punto, motivo y Dentro → Fuera. Confirmar que no aparece cédula completa en respuestas ni pantallas del operador.
8. Revocar operador desde el panel y comprobar que su siguiente operación devuelve 401. No basta ocultar controles en la interfaz.
9. Probar cámara denegada, permisos desde Ajustes, rotación, cierre de proceso, QR múltiple, QR desconocido, manilla sin asignar y falta de red.
10. Comprobar flujo con Android 6+ y al menos un Android reciente, pantalla pequeña y brillo exterior. Registrar modelo, versión, usuario, punto, UUIDs y resultados.

Conservar el acta de estas pruebas antes de usar el sistema para autorizar público. Los archivos entregados permiten ejecutarlas; no se presentan como pruebas ya realizadas.

