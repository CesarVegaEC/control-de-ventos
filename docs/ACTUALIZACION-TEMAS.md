# Actualización de marca y temas del panel

Se aplicaron los siguientes cambios a la plataforma web:

- Título y marca: SHELIAK-EVENTOS.
- Subtítulo: RSV fiestas de Quito.
- Texto inferior derecho: Supplytechnologyec.
- Botón «Tema oscuro» / «Tema claro» en la cabecera, disponible también al iniciar sesión.

El tema inicial conserva la apariencia clara actual. La elección se guarda en el navegador y se restaura al abrir el panel; no depende del usuario que inicia sesión. Si el navegador bloquea el almacenamiento local, se puede cambiar de tema durante la visita.

## Aplicar en el hosting

El ZIP SHELIAK-actualizacion-temas.zip contiene tres archivos del panel y esta guía:

- server/public/index.html
- server/public/style.css
- server/public/theme.js (archivo nuevo)

Copiarlos en la misma carpeta pública del panel, respetando las rutas relativas. Si el panel está en public_html/evento, colocar allí los tres archivos; no crear una carpeta server/public adicional dentro de evento. Conservar app.js, la API y el resto de archivos existentes.

Recargar con Ctrl+F5. El nuevo index.html carga la versión actualizada del CSS y el script de tema para evitar reutilizar estilos anteriores del navegador.

No requiere migración de base de datos ni reinstalación de la APK. La actualización conserva la selección de las 15 manillas disponibles.

## Comprobación

Se comprobó la sintaxis de JavaScript y el funcionamiento del selector, la restauración de la preferencia y el comportamiento cuando el navegador bloquea localStorage. Se revisaron las referencias de variables CSS de ambos temas. La revisión visual en un navegador real queda pendiente en este entorno.
