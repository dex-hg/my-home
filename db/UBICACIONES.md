# Mapas y ubicaciones de My Home

Entrega verificada el 9 de noviembre de 2026. Implementa MEJ-03 y MEJ-08 del [plan local](../docs/PLAN-MEJORAS.md).

## Recorrido del propietario

Al publicar o corregir un anuncio, se conserva la dirección escrita y se exige seleccionar un punto y confirmar que corresponde al inmueble. La búsqueda por calle o referencia acerca el mapa; el resultado debe ajustarse y confirmarse. No sustituye automáticamente la dirección escrita ni determina la zona comercial del filtro.

El marcador admite clic, arrastre y selección del centro después de mover el mapa con el teclado. También se pueden escribir coordenadas decimales. No se solicita la ubicación del dispositivo. Cambiar el punto o la dirección escrita retira la confirmación anterior del formulario.

En **Mis publicaciones**, «Confirmar ubicación» permite ubicar un anuncio heredado y «Ver o cambiar ubicación» permite consultar o editar uno ya confirmado. El servidor comprueba propiedad, versión del anuncio y disponibilidad. Un punto distinto o una primera confirmación vuelve el anuncio a pendiente, retira su aprobación y registra el cambio en el historial. Guardar exactamente el mismo punto confirmado conserva su estado.

Las visitas existentes conservan sus datos. El anuncio pendiente deja de admitir reservas nuevas. Una propuesta de alquiler pendiente o aceptada bloquea el cambio; el inmueble alquilado se consulta sin edición. Los anuncios rechazados se actualizan desde **Corregir y reenviar**, junto con las demás observaciones de la administración.

## Consulta pública y revisión

El catálogo y la ficha muestran coordenadas cuando el anuncio tiene propietario, está aprobado y su punto está confirmado y dentro de los rangos numéricos válidos. Los anuncios sin ubicación confirmada conservan su ficha y muestran «Ubicación por confirmar» sin marcador. Las coordenadas pendientes tampoco se incluyen en el JSON público.

Cada marcador individual representa el punto guardado. Los grupos responden a celdas de 52 píxeles proyectados en el nivel de zoom actual; su posición es el promedio de los puntos del grupo. Al acercar se recalculan los grupos. El cuadro de información permite abrir todas sus fichas, incluso cuando varios inmuebles comparten coordenadas, conservando los filtros de búsqueda.

La ficha incluye un mapa y un enlace a OpenStreetMap con el mismo punto. El administrador abre «Revisar ubicación» desde el expediente para consultar las coordenadas pendientes en un mapa de solo lectura. Otro propietario o un inquilino no puede abrir esa pantalla privada.

## Límite de referencia de SJL

Se incluye una copia de la geometría del INEI en [limite-sjl.geojson](../src/main/resources/static/datos/limite-sjl.geojson). La selección procede del ubigeo **150132**, distrito San Juan de Lurigancho, capa `Interoperabilidad:ig_distrito`. Es un `MultiPolygon` en EPSG:4326; GeoJSON ordena cada par como longitud y latitud.

El servicio WFS del INEI se obtuvo del [catálogo nacional de servicios WFS de GeoIDEP](https://www.geoidep.gob.pe/catalogo-nacional-de-servicios-web/servicio-de-descarga-wfs). La descarga se realizó el 9 de noviembre de 2026 desde [GetFeature para el ubigeo 150132](https://geoespacial.inei.gob.pe/Interoperabilidad/ig_distrito/wfs?service=WFS&version=2.0.0&request=GetFeature&typeNames=Interoperabilidad%3Aig_distrito&outputFormat=application%2Fjson&srsName=EPSG%3A4326&cql_filter=ubigeo%3D%27150132%27).

La respuesta de origen identifica como fuente el **V Censo Nacional Económico**, período `1`, y fecha de registro `2022-07-22T01:39:29Z`. La fecha de descarga no representa una actualización del levantamiento. La copia conserva la geometría y registra su fuente, ubigeo, período, fecha de consulta y URL. Se presenta como límite de referencia para el alcance del sistema; no acredita linderos de una propiedad.

El backend carga la geometría local al arrancar. Rechaza coordenadas ausentes, no finitas, fuera del rango geográfico o fuera del polígono. Comprueba los anillos exteriores y los huecos; el borde exterior admite una tolerancia de `1e-9` grados para las operaciones numéricas. El navegador utiliza el mismo contorno como ayuda, mientras el servidor decide la validez final. No se consulta el WFS al publicar cada anuncio.

Para actualizar el límite, descargar otra vez el mismo ubigeo del servicio oficial, conservar el origen y la fecha de la geometría, revisar el distrito y el orden de ejes, ejecutar las pruebas de territorio y publicaciones y comprobar puntos próximos a sus bordes. La sustitución de datos debe quedar revisada y versionada.

## Proveedores y configuración

Se utiliza Leaflet 1.9.4 instalado mediante WebJars. Las baldosas predeterminadas son las estándar de OpenStreetMap. La [política de baldosas de OpenStreetMap](https://operations.osmfoundation.org/policies/tiles/) exige atribución visible y prohíbe la descarga masiva. El navegador las solicita directamente, conserva su comportamiento normal de caché y Referer y no realiza precarga masiva ni descarga sin conexión. El mapa muestra los créditos de OpenStreetMap y del contorno del INEI.

La búsqueda utiliza el [servidor público de Photon](https://github.com/komoot/photon) con su [API de búsqueda](https://github.com/komoot/photon/blob/master/docs/api-v1.md). Es un servicio externo sin garantía de disponibilidad; debe sustituirse por una instancia propia o un proveedor compatible si el volumen lo requiere. No se utiliza Nominatim.

Solo un propietario autenticado puede buscar desde `GET /ubicaciones/buscar?direccion=...`. La consulta se envía a Photon al pulsar Buscar o Enter, con un área de SJL y un máximo de 10 candidatos. El backend filtra nuevamente por el polígono y devuelve hasta cinco referencias. No se envían a Photon la identidad de la cuenta, sus documentos ni las coordenadas guardadas del inmueble. Sí se transmite el texto escrito en el buscador; la interfaz identifica al proveedor antes de buscar.

Las consultas admiten de 3 a 160 caracteres. La caché en memoria conserva hasta 128 búsquedas normalizadas durante 24 horas y se vacía al reiniciar. La aplicación separa las consultas externas nuevas por al menos 1,1 segundos; una solicitud anticipada recibe HTTP 429. La conexión tiene un límite de 3 segundos y la respuesta de 5 segundos; el navegador cancela su espera a los 8 segundos. No se registran direcciones consultadas ni errores completos del proveedor.

No se necesita una clave para los proveedores predeterminados. Estos valores opcionales pueden añadirse a la configuración privada `config/application-local.properties` y requieren reiniciar:

```properties
myhome.mapas.geocodificador-url=https://photon.komoot.io
myhome.mapas.baldosas-url=https://tile.openstreetmap.org/{z}/{x}/{y}.png
```

El geocodificador debe devolver la estructura de Photon y admitir `/api/`, `q`, `limit`, `lat`, `lon` y `bbox`. La URL de baldosas debe usar HTTPS e incluir `{z}`, `{x}` e `{y}`. Cambiar el proveedor requiere revisar y adaptar sus créditos y condiciones de uso en `mapas.js`; las credenciales privadas no deben incluirse en una URL enviada al navegador.

## Fallos y alternativas

Una búsqueda sin resultados, una espera agotada o una respuesta inválida permiten seguir colocando el marcador o escribiendo coordenadas. Si Leaflet no carga, el selector muestra los campos manuales. Si falla el mapa base, se informa del problema y permanecen disponibles los datos y la lista. Si falta el contorno en el navegador, la validación del servidor continúa siendo obligatoria. No se guarda un centro de zona como alternativa a un error.

## Migración y verificación

[V10](migration/V10__ubicaciones_confirmadas.sql) añade `ubicacion_confirmada NOT NULL DEFAULT FALSE` sin cambiar las coordenadas existentes. El valor no se deduce del sello de aprobación anterior. Una restricción comprueba que un punto confirmado tenga ambas coordenadas en rango y el historial admite la acción `UBICACION`. La pertenencia a SJL se valida en el servicio de la aplicación.

Para una base existente, conservar un respaldo antes de aplicar la migración y arrancar con el procedimiento de desarrollo del README. No editar V10 después de aplicarla; cualquier cambio posterior del esquema necesita otra migración. Los anuncios heredados se confirman individualmente desde su cuenta propietaria. Los registros sin propietario requieren primero la asignación administrativa existente.

La entrega aprobó **180 pruebas** con PostgreSQL temporal: migraciones, persistencia del punto elegido, confirmación obligatoria, revisión, visitas conservadas, propuestas vigentes, permisos, CSRF, campos no admitidos, edición concurrente, filtrado territorial y errores del geocodificador. Los proveedores se simulan en las pruebas automáticas para que su disponibilidad no decida el resultado de la suite. Además se comprobó una búsqueda pública real y el recorrido de propietario, administrador y visitante en navegador con datos ficticios y una base independiente.

El selector y el catálogo se revisaron en 320, 768, 1024 y 1440 píxeles, con comprobaciones visuales en temas claro y oscuro. El resultado de la suite y las capturas se guardan en `target/`, fuera de Git, y pueden eliminarse al limpiar esa carpeta. El [plan local](../docs/PLAN-MEJORAS.md) identifica la evidencia concreta de esta ejecución.
