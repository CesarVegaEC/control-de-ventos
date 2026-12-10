# APK 1.1 · Resultado de verificaciones

Documento histórico de la versión 1.1. La versión actual usa PNG originales; consultar ACTUALIZACION-APK-1.2.md y APK-1.2-PRUEBAS.md.

Fecha de entrega: 30 de noviembre de 2026.

## API y estados — ejecutado

29 grupos de integración aprobados sobre MySQL Community 8.4.13, PHP 8.4.24 y dos procesos HTTP independientes. Resultado completo en test-results.json.

Los 21 grupos previos siguen cubriendo importación completa, ceros, QR sensibles a mayúsculas, entregas por operador, permisos administrativos, ciclos de entrada/salida, reingreso, auditoría, IP de origen, logout y revocación.

Los ocho grupos nuevos verifican:

1. Consulta manual de QR original Aa0001/aa0001 y comprador con sufijo; no cambia estado, cantidad de operaciones ni auditoría.
2. Números inexistentes, formato incorrecto, número enviado como entero y manilla sin asignar.
3. Entrada, reingreso rechazado con hora/punto, salida, salida repetida y varios ciclos manuales; auditoría entry_number con motivo, actor, UTC, punto y estados.
4. El operador puede ver historial limitado pero no historial administrativo ni desbloquear; un campo force enviado al movimiento no evita el estado Dentro.
5. Escaneo y validación manual concurrentes sobre la misma fila: exactamente una aprobación.
6. Dos validaciones manuales simultáneas con igual UUID y corte de respuesta antes de consumir el cuerpo: misma respuesta y un solo registro; reutilizar el UUID en otra ruta produce conflicto.
7. Fallo de auditoría manual inyectado: rollback de estado y operación; el mismo UUID puede reintentarse al resolver el fallo.
8. Historial limitado en páginas de 50, cédulas ocultas en motivos y filas que contienen únicamente time, point_reason y operator.

El transporte de la suite usa HTTP en loopback con marca HTTPS simulada, como en las pruebas previas. Esto verifica la aplicación y las transacciones, no el certificado del dominio público. No se han usado credenciales ni escrito datos en la API pública.

## Cliente y QR — ejecutado

34 comprobaciones JVM aprobadas con el código Java que utiliza la APK, mediante Test-AndroidClient.ps1. Resultado en android-client-results.txt.

- Pausa después de la primera lectura y bloqueo de una segunda operación durante envío.
- Después de aceptar, el mismo QR se bloquea hasta dejar de detectarlo durante tres cuadros; otro QR puede leerse de inmediato. Se respeta mayúsculas/minúsculas también en este bloqueo.
- Estado Sin confirmación: no permite aceptar, iniciar otra lectura ni abrir validación manual.
- Reconocimiento del resultado sin movimiento nuevo y recuperación explícita de la lectura.
- Validación manual y rechazo de códigos de aprobación que no correspondan al modo/ruta o carezcan de approved=true.
- URL fija, rechazo de HTTP/otro origen y conservación del origen antiguo o desconocido.
- Generación y lectura de QR por ZXing con Aa0001, aa0001, 000001, A1 y z9Z0, conservando texto exacto y ceros.
- Matrices distintas para mayúsculas/minúsculas y rechazo de contenido fuera del formato.

Estas pruebas ejercitan la lógica del cliente y el codificador, no sustituyen la cámara o el sonido de Android. La máquina de estados probada no contiene una llamada de red en su aceptación.

## Compilación, firma y actualización — ejecutado

assembleDebug y lintDebug completados con JDK 17 y Android SDK 35. Android mínimo 23. Lint: cero errores, cuatro advertencias de internacionalización de textos en español.

Se verifican con apksigner la firma de la APK nueva y la coincidencia del certificado con la versión anterior. aapt confirma com.umbral.event y el incremento de versionCode 1 → 2, versionName 1.0 → 1.1. Evidencia en compatibilidad-apk.json y apk-signature.txt.

El archivo Vault.java conserva Android Keystore, el alias umbral_session y AES-GCM. Las preferencias y reglas de exclusión de backups se mantienen. El origen de una pendiente se almacena dentro del mismo bloque cifrado.

ADB pudo iniciarse y consultar dispositivos, pero la lista de teléfonos/emuladores está vacía. La compatibilidad de instalación se comprobó por metadatos y firma; la instalación sobre un teléfono sigue pendiente.

## Panel web — conservado

Se comparan los SHA-256 de index.html, app.js, style.css y theme.js antes y después de esta tarea. Los cuatro archivos permanecen idénticos.

Por tanto, esta tarea conserva el nombre SHELIAK-EVENTOS, RSV fiestas de Quito, Supplytechnologyec, los dos temas y las primeras 15 manillas mediante casillas para operador/administrador. Los nuevos permisos de validación son rutas aparte; no eliminan restricciones administrativas.

## Cámara y respuesta visual/sonora — pendiente en dispositivo

1. Instalar la nueva APK sobre la anterior sin desinstalar. Verificar cuentas y datos cifrados conservados.
2. Iniciar sesión con usuario/contraseña únicamente; comprobar que no aparece campo de URL.
3. Revisar el orden de encabezado, perfil, punto, modo, cámara, número, comprador y aceptación en pantalla pequeña y grande.
4. Con manilla asignada y Fuera, escanear: un solo envío, fondo verde, un pitido y número con cinco dígitos más comprador enmascarado.
5. Mantener el QR ante la cámara: no debe repetir solicitudes ni tonos hasta pulsar Aceptar y escanear siguiente.
6. Repetir ingreso sin salida: fondo rojo, tono de error, «Ya está dentro», ingreso vigente y tabla de tres columnas. Aceptar solo debe reactivar la cámara; no debe generar un movimiento por sí mismo.
7. Probar Salida y salida repetida, QR desconocido y manilla sin asignar. Verificar los estados vacíos.
8. Probar varios QR en el encuadre, cámara denegada y retorno desde Ajustes tras conceder permiso.
9. Verificar volumen de notificación y audibilidad de los dos tonos; el modo silencioso o volumen del dispositivo puede impedir oírlos.

## Validación por número — pendiente en dispositivo

1. Como operador y administrador, abrir Validación por número y consultar exactamente 00001.
2. Comparar número, contenido Aa0001 y cédula parcial con la base. Confirmar que consultar y generar la imagen no agrega movimiento.
3. Consultar 00002, cuyo QR es aa0001, y comprobar la diferencia de contenido. No deducir correspondencia por semejanza visual de un QR dañado.
4. Pulsar Validar entrada/salida: debe aplicar los mismos estados, color, tono, historial e idempotencia del escaneo.
5. Editar el número después de consultar: el botón debe solicitar una nueva consulta en lugar de validar los datos anteriores.
6. Probar 99999, número incompleto, manilla sin asignar y una que siga Dentro. Confirmar que no hay desbloqueo manual implícito.
7. Revisar en auditoría Validación por número con usuario, UTC, punto y estados.

## Conexión móvil y pendientes — pendiente en dispositivo/hosting

1. Desactivar Wi-Fi y usar datos con VPN de IP fija autorizada. Verificar certificado válido del dominio fijo y las reglas de IP antes de PHP.
2. Cortar la respuesta del movimiento con un proxy de pruebas después de que se confirme en MySQL: Sin confirmación del servidor, sin aprobación y sin botón de aceptación habilitado.
3. Cerrar/reabrir la APK y reintentar explícitamente: mismo UUID, mismo resultado y una sola auditoría.
4. Renovar una sesión vencida con la misma cuenta y reintentar sin cambiar el cuerpo ni origen.
5. Probar una actualización con pendiente de otra API: debe conservarla cifrada y bloquear todo reenvío hacia la API fija. Preparar la recuperación indicada en ACTUALIZACION-APK-1.1.md sin borrar datos.
6. Ejecutar simultáneamente un teléfono por cámara y otro por número: solo uno debe autorizar el ingreso.
7. Repetir con VPN desactivada: rechazar por IP aun con X-Forwarded-For falsificado. Con proxy, verificar también que el origen directo esté cerrado.

El despliegue en hosting y estas pruebas físicas no se presentan como completados.
