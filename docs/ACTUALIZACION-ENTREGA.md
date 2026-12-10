# Actualización de Entrega · 30 de noviembre de 2026

La pestaña Entrega obtiene desde la base de datos los primeros 15 números de manilla que todavía no tienen comprador asignado, ordenados de menor a mayor y con sus cinco dígitos. Se seleccionan una o varias casillas y se confirma la entrega al comprador.

Al abrir Entrega, pulsar Actualizar lista o completar una entrega, se vuelve a consultar la disponibilidad. Al actualizar se conservan las casillas seleccionadas que sigan disponibles. Si otra persona asignó alguna mientras la pantalla estaba abierta, el servidor rechaza la doble asignación y la lista se actualiza conservando los datos del comprador.

Si quedan menos de 15, se muestran todas las restantes. Cuando no queda ninguna, se indica «No hay manillas sin asignar». No se habilita Confirmar entrega hasta seleccionar al menos una casilla y tener una lista consultada correctamente.

## Actualizar el hosting existente

El ZIP Umbral-actualizacion-entrega.zip incluye estos cuatro archivos con sus rutas del proyecto:

- server/public/index.html
- server/public/app.js
- server/public/style.css
- server/public/api/index.php

1. Guardar una copia de esos cuatro archivos en el hosting.
2. Sustituirlos en el mismo directorio público donde está instalado el panel; la carpeta api conserva su ubicación.
3. Si se fijó manualmente $privateRoot en api/index.php durante la instalación, conservar esa ruta privada al actualizar. Si se utiliza MANILLAS_ROOT, mantener su configuración actual.
4. Recargar el panel con Ctrl+F5 e iniciar sesión como administrador.
5. Abrir Entrega: deben aparecer hasta 15 casillas, de menor a mayor. Seleccionar y confirmar una entrega de prueba; esos números deben desaparecer y la lista debe reponerse.

No se requiere migración, reimportar el CSV, crear usuarios ni instalar otra APK. Esta actualización utiliza la base y cuentas existentes. El paquete de actualización no incluye config.php ni .htaccess.

## Verificación local

21 grupos de integración aprobados en MySQL 8.4.13. Se comprobaron lista inicial, orden, ceros, permisos, exclusión después de asignar, huecos, menos de 15 disponibles y lote agotado, además de las pruebas previas de concurrencia y auditoría. JavaScript y PHP pasaron comprobación sintáctica.

El endpoint nuevo es GET api/index.php?r=available-bands y devuelve numbers como una lista de cadenas, por ejemplo ["00001","00002"]. Su consulta no reserva manillas; la asignación final mantiene el bloqueo transaccional y la protección frente a doble entrega.

La revisión visual en navegador no se ejecutó en este entorno. Comprobar casillas y distribución adaptable en el navegador utilizado en el evento después de actualizar.
