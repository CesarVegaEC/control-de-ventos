# Entregas web para operadores

Las cuentas con perfil operador ya pueden registrar entregas desde la plataforma web. Al iniciar sesión se abre Entrega, con las primeras 15 manillas disponibles y las casillas para asignarlas al comprador por nombre y cédula.

El operador puede consultar disponibilidad y registrar una entrega. Importación de lote, consulta administrativa de manillas, historial, desbloqueo, estadísticas generales y gestión de usuarios siguen reservados al administrador. Los permisos se verifican en la API, además de controlar qué pestañas muestra el panel.

Cada entrega registra el operador individual que la realizó. Se conservan asignación atómica, rechazo de doble entrega y reintento con el mismo identificador. Las cuentas desactivadas no pueden registrar entregas.

## Aplicar en el hosting

El ZIP SHELIAK-actualizacion-operadores.zip incluye:

- server/src/Core.php: lógica privada y permiso de entrega.
- server/public/api/index.php: acceso a las manillas disponibles.
- server/public/index.html: pestañas según el perfil.
- server/public/app.js: flujo de entrega para operadores.
- server/public/style.css y server/public/theme.js: estilos y selector de tema actuales.
- Esta guía.

Guardar una copia de los archivos existentes y sustituirlos en sus ubicaciones:

1. Core.php debe ir al directorio PRIVADO src que utiliza la instalación, por ejemplo /home/CUENTA/manillas-private/src/Core.php. No subir src/ al directorio público.
2. Los archivos de server/public/ van a la carpeta pública actual del panel. El archivo api/index.php conserva la subcarpeta api/.
3. Si se fijó manualmente $privateRoot en api/index.php, conservar esa ruta al actualizar. Mantener la variable MANILLAS_ROOT si se usa esa configuración.
4. Conservar config.php y las reglas .htaccess existentes; no están incluidos en este ZIP.
5. Recargar con Ctrl+F5 e iniciar sesión con una cuenta de operador existente. Seleccionar manillas, introducir comprador y confirmar la entrega.

No requiere migración ni modificación de perfiles existentes. No promover operadores a administradores: el permiso de entrega se habilita para el perfil operador. No requiere reinstalar la APK.

## Verificación

21 grupos de integración aprobados en MySQL 8.4.13. Se comprobó entrega múltiple por operador, usuario correcto en la auditoría, repetición idempotente, dos operadores intentando entregar la misma manilla y rechazo de funciones administrativas.

La desactivación de una cuenta impide consultar disponibilidad y registrar entregas con su token anterior. El filtro por IP y HTTPS sigue aplicándose a todos los endpoints.

Se comprobó también la lógica de la interfaz ejecutando el JavaScript con elementos de documento simulados: el operador ve Entrega, no realiza consultas administrativas y vuelve a Entrega al iniciar sesión después de un administrador. Esto no sustituye la revisión visual del navegador, pendiente en este entorno.
