# Repositorio público

Código fuente: https://github.com/CesarVegaEC/control-de-ventos

El repositorio contiene la aplicación Android, el panel web, la API PHP, las migraciones MySQL, las herramientas y las pruebas. `examples/manillas-1000.csv` es un lote de ejemplo para una instalación de pruebas independiente.

Se excluyen los archivos de configuración reales, las claves de firma, los motores y bases de datos locales de prueba, los paquetes compilados de `dist/`, las correcciones específicas del evento y el lote real de números, contenidos QR, imágenes y manifiestos. Estos archivos permanecen en el equipo y no deben agregarse al repositorio público.

Para otra instalación, copiar `server/config.example.php` a `server/config.php` en el servidor, generar las claves privadas y configurar HTTPS, permisos e IPs según `DESPLIEGUE.md`. Preparar un lote propio e instalar sus imágenes y su manifiesto en la carpeta privada del hosting. La aplicación conserva la URL de API actual; revisarla antes de usar el código para otro evento.

Para compilar Android, instalar JDK 17 y Android SDK 35 y ejecutar `gradlew.bat assembleDebug lintDebug` desde `android/` (o `./gradlew` en Linux/macOS). Las herramientas portátiles usadas por los scripts PowerShell locales no se distribuyen en GitHub. Una APK recompilada con otra clave de firma no puede actualizar directamente la APK existente: conservar la clave original fuera del repositorio.

El README y los informes históricos describen entregables y pruebas del entorno local. Los APK y ZIP allí mencionados permanecen en `dist/` del equipo; no forman parte de esta publicación. Las pruebas que leen PNG originales requieren el lote privado instalado localmente y no funcionarán solo con el clon público.
