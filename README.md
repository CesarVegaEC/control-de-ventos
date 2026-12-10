# SHELIAK-EVENTOS · Entrega y control de manillas

Sistema independiente: API PHP con MySQL, panel web adaptable y aplicación Android con cámara. Todos los archivos del proyecto están en esta carpeta.

La [publicación en GitHub](docs/REPOSITORIO-PUBLICO.md) contiene el código fuente y excluye credenciales, lotes reales de acceso y paquetes compilados. Los entregables `dist/` y los lotes originales mencionados abajo permanecen en el equipo local.

## Entregables

- dist/SHELIAK-pruebas-v1.2.apk (también dist/Umbral-pruebas.apk): APK de pruebas, versión 1.2 / código 3, misma firma y aplicación com.umbral.event que la anterior. Android 6.0+.
- android/: código Java, CameraX y modelo QR de ML Kit incluido en la APK.
- server/public/: panel HTML/CSS/JavaScript y entrada de API.
- server/src/ y server/bin/: lógica privada y herramientas CLI.
- server/migrations/001_initial.sql: esquema InnoDB para una base exclusiva.
- examples/manillas-originales.csv: las 1.000 relaciones del lote real, asociadas a sus PNG originales. El CSV manillas-1000.csv se conserva como ejemplo histórico.
- [Despliegue](docs/DESPLIEGUE.md): hosting compartido, HTTPS, IPs y proxy.
- [API](docs/API.md): contrato, permisos y reintentos.
- [Verificación](docs/VERIFICACION.md): resultados ejecutados y protocolo de campo.
- tests/integration.mjs: pruebas con conexiones concurrentes reales.
- Build.ps1: compilación y Android Lint con las herramientas del entorno actual.
- Test-AndroidClient.ps1: 39 comprobaciones JVM de estados, origen de pendientes e integridad de los PNG originales.
- Verify-OriginalImages.ps1: decodifica y verifica las 1.000 imágenes sin regenerarlas.
- [Actualización APK 1.2](docs/ACTUALIZACION-APK-1.2.md): PNG privados, API y nueva pantalla.
- [Pruebas APK 1.2](docs/APK-1.2-PRUEBAS.md): resultados actuales y pendientes.
- [Actualización APK 1.1](docs/ACTUALIZACION-APK-1.1.md): API, instalación, firma y recuperación de pendientes.
- [Pruebas de APK](docs/APK-PRUEBAS.md): resultados y comprobaciones físicas pendientes.

## Operación

1. Crear base exclusiva, configurar HTTPS, IPs y administrador según la guía.
2. Entrar al panel como administrador e importar el CSV completo. Se permite una sola importación.
3. Con una cuenta de operador o administrador, registrar nombre y cédula del comprador; seleccionar con casillas una o varias de las primeras 15 manillas sin asignar, ordenadas de menor a mayor. Después de entregar se consultan las siguientes disponibles.
4. En Android, iniciar sesión con usuario y contraseña; la API fija es https://api3.supplytechnologyec.com/api/index.php. Elegir punto y Entrada o Salida.
5. Escanear con la cámara integrada o usar Validación por número. Consultar el número y su PNG original no cambia el estado; el botón Validar entrada/salida envía el movimiento. Solo la respuesta confirmada autoriza el paso. Aceptar y escanear siguiente únicamente reconoce el resultado.
6. Si hay una solicitud pendiente, reintentar la misma operación. No borrar datos ni reinstalar mientras esté pendiente.
7. Administrador: buscar por número, comprobar cédula y proporcionar motivo para pasar de Dentro a Fuera.

Los QR distinguen mayúsculas: Aa0001 y aa0001 son dos manillas distintas en el ejemplo. La cédula conserva sus ceros, se coteja mediante HMAC y solo se muestra su sufijo. Se exige formato numérico de 6 a 20 dígitos; no se calcula un dígito verificador nacional.

## Verificación realizada

36 grupos de integración aprobados en MySQL 8.4.13 (distribución 8.4.13.1), y 17 en MariaDB 11.4.5. Incluyen concurrencia, ciclos, reintentos, permisos, desbloqueo y rollback al fallar auditoría. La suite de MySQL corta la respuesta HTTP antes de consumir el cuerpo. Compilación y Android Lint completados.

La APK todavía necesita prueba instalada con cámara real. HTTPS público, reglas Apache del hosting, proxy/origen y datos móviles por VPN de IP fija están pendientes de infraestructura, según lo acordado. La revisión visual del panel no se completó por acceso denegado de la herramienta de navegador. Detalles en la guía de verificación.

## Compilar en otro equipo

Instalar JDK 17 y Android SDK 35; definir ANDROID_HOME o crear android/local.properties con sdk.dir. Desde android/, ejecutar:

    gradlew.bat assembleDebug lintDebug

En Linux/macOS, usar ./gradlew. El wrapper descarga Gradle 8.9. En este equipo basta ejecutar .\Build.ps1 -Offline.

La APK entregada es de pruebas. Para distribución estable, generar y custodiar una clave de firma propia; usar assembleRelease con firma configurada fuera del repositorio. No se incluye una clave privada de producción.

