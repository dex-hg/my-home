# Base de datos de My Home

- [V1, esquema base en SQL](migration/V1__consolidar_estructura.sql). Maven incorpora las migraciones SQL al JAR para que las ejecute Flyway.
- [V2, migración de credenciales](../src/main/java/db/migration/V2__SanearCredenciales.java). Convierte las claves heredadas a bcrypt cuando corresponde y vacía la columna antigua. Las cuentas administrativas heredadas y las claves inválidas o compartidas requieren restablecimiento.
- [V3, calendario de visitas](migration/V3__calendarizar_visitas.sql). Añade una fecha al turno y evita dobles reservas por inmueble o visitante. Las citas antiguas conservan el texto de su horario en el historial.
- [V4, motivo de rechazo](migration/V4__motivo_rechazo_inmueble.sql). Añade un campo opcional a los anuncios existentes para guardar el motivo al rechazar un anuncio.
- [V6, cierre del alquiler](migration/V6__confirmar_alquiler.sql). Registra propuestas y disponibilidad del inmueble.
- [V7, avisos de alquiler](migration/V7__notificaciones_alquiler.sql). Crea la bandeja y avisa de propuestas pendientes anteriores.
- [V8, historial de anuncios](migration/V8__historial_anuncios.sql). Conserva decisiones y correcciones; recupera la última decisión conocida sin inventar datos anteriores ausentes.
- [V9, avisos de anuncios y visitas](migration/V9__avisos_anuncios_visitas.sql). Añade los tipos de aviso y vincula cada decisión con su inmueble e historial. Conserva los avisos previos y no genera avisos retrospectivos.
- [V10, ubicaciones confirmadas](migration/V10__ubicaciones_confirmadas.sql). Distingue las referencias heredadas del punto confirmado por el propietario y permite registrar cambios de ubicación en el historial.
- [V11, archivos de anuncios](migration/V11__archivos_de_anuncios.sql). Añade sustentos privados con versiones, fotografías y portadas, y el vínculo entre el historial de decisiones y sus documentos.
- [V12, disponibilidad para visitas](migration/V12__disponibilidad_de_visitas.sql). Añade la configuración versionada de horario semanal y excepciones por inmueble. Las filas de visitas anteriores se conservan.
- [V13, verificación por correo](migration/V13__verificacion_por_correo.sql). Guarda las huellas HMAC de los códigos, sus intentos y su vigencia. Las cuentas existentes empiezan con el correo por confirmar y los dos pasos desactivados.
- [V14, avisos por correo](migration/V14__avisos_por_correo.sql). Añade las preferencias de correo y la cola transaccional de envíos de avisos nuevos.
- [V15, jerarquía administrativa](migration/V15__jerarquia_administrativa.sql). Identifica al administrador principal por su ID y permite guardar el rol previo de una cuenta con acceso operativo.
- [V16, vetos por cuenta](migration/V16__vetos_por_cuenta.sql). Guarda las decisiones y relaciona las visitas y propuestas afectadas con el historial de veto.
- [V17, referencia fija de ubicación](migration/V17__referencia_fija_de_ubicacion.sql). Recupera el primer punto aprobado a partir de movimientos enlazados del historial. Cuando falta evidencia histórica, toma el punto confirmado y aprobado vigente.
- [V18, revisión de fotos](migration/V18__revision_de_fotos.sql). Conserva la galería existente y registra los lotes, la cola de análisis y las decisiones por fotografía.
- [V19, cotejo de sustentos](migration/V19__cotejo_de_sustentos.sql). Asocia cada cotejo al documento y a la edición del expediente. La Mesa puede solicitar el cotejo de anuncios anteriores.
- [V20, conversaciones y reportes](migration/V20__conversaciones_y_reportes.sql). Registra conversaciones privadas, sus mensajes y los reportes de moderación.
- [V21, correos transaccionales](migration/V21__contenido_de_correos_transaccionales.sql). Amplía la cola para guardar la versión y el contenido que se usa en cada intento. Conserva las claves de los avisos en curso.
- [V22, recuperación de contraseña](migration/V22__restablecimiento_de_contrasena.sql). Guarda una huella por cuenta, su vigencia y su estado de uso. Incluye el aviso de confirmación en la cola transaccional.
- [V23, datos y costos de vivienda](migration/V23__datos_y_costos_de_vivienda.sql). Añade los datos de ficha con importes exactos y deja sin completar los campos que no existen en los anuncios heredados.
- [V24, vigencia de anuncios](migration/V24__vigencia_de_anuncios.sql). Registra la pausa, la última confirmación de disponibilidad y sus movimientos. La pausa es independiente del estado del alquiler.
- [V25, favoritos de inmuebles](migration/V25__favoritos_de_inmuebles.sql). Guarda una relación única por cuenta e inmueble y conserva el título que la persona conoció al guardar el favorito.
- [V26, búsquedas guardadas](migration/V26__busquedas_guardadas.sql). Guarda filtros y preferencias para las alertas de coincidencias.
- [V27, registro de alquileres](migration/V27__registro_de_alquileres.sql). Conserva las condiciones pactadas y registra el cierre y la reapertura.
- [V28, contratos privados](migration/V28__contratos_privados_de_alquiler.sql). Guarda los contratos y sus versiones.
- [V29, retiro de contraseñas en claro](migration/V29__retirar_contrasenas_en_claro.sql). Elimina la columna antigua después de comprobar que no quedan valores heredados.
- [V30, acceso al esquema privado](migration/V30__restringir_acceso_al_esquema.sql). Aplica RLS y los permisos del backend en el esquema `myhome`.
- [V31, límite de fotografías](migration/V31__ampliar_limite_de_fotos.sql). Permite retirar hasta diez fotografías en un lote de reemplazo.
- [Datos ficticios para pruebas visuales](DATOS-PRUEBA.md). Carga SQL opcional con cuentas y escenarios para recorrer el sistema.
- [Esquema original de PostgreSQL 16](legado/script_bd_myhome_postgresql16.sql). Contiene las siete definiciones de tablas recuperadas del historial. Se usa para probar la migración desde el esquema anterior y se comparte sin registros ni credenciales.

Maven coloca las migraciones SQL de esta carpeta y la clase compilada de V2 en la misma ruta del classpath, `db/migration`. Flyway detecta ambas fuentes y ejecuta las migraciones en orden de versión. V2 está escrita en Java para convertir las credenciales a bcrypt.

## Crear una instalación nueva

Instala PostgreSQL 18 y arranca su servicio. Conéctate con `psql` usando la cuenta administradora de tu instalación. Cambia `postgres` si tu cuenta tiene otro nombre. En Windows puedes abrir SQL Shell (psql) desde el menú Inicio.

```sh
psql -h 127.0.0.1 -p 5432 -U postgres -d postgres
```

Ejecuta estas instrucciones en `psql`. El comando `\password` pide la contraseña sin escribirla en el SQL. Si el rol ya existe, reutilízalo con su contraseña o crea un rol con otro nombre y actualiza la configuración local.

```sql
CREATE ROLE myhome_app LOGIN;
\password myhome_app
CREATE DATABASE myhome_sjl OWNER myhome_app ENCODING 'UTF8' TEMPLATE template0;
\q
```

Completa [la conexión local](../config/README.md#postgresql-y-arranque) con la clave del rol. Si elegiste otro puerto al instalar PostgreSQL, usa el mismo puerto en `psql` y en la URL JDBC. El rol dueño de la base puede aplicar las migraciones.

Inicia desde la [raíz del repositorio](../README.md#ejecución-local) con el perfil `desarrollo`. Flyway prepara las tablas y registra cada versión en `flyway_schema_history` antes de que se abra el servidor web. El catálogo inicia vacío. Crea cuentas desde el registro y [crea un administrador](../src/main/README.md#crear-el-administrador-o-restablecer-una-cuenta) cuando necesites revisar publicaciones.

## Actualizar una base que ya usa Flyway

En desarrollo, el comando habitual de arranque aplica las migraciones pendientes. Para preparar una base por separado, detén My Home, respalda la base y ejecuta el siguiente comando desde la raíz. Flyway conserva el historial y el proceso termina al preparar el esquema.

**Windows con PowerShell**

```powershell
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.arguments=--spring.main.web-application-type=none --spring.flyway.enabled=true --spring.flyway.baseline-on-migrate=false'
```

**Linux o macOS**

```sh
sh ./mvnw spring-boot:run '-Dspring-boot.run.arguments=--spring.main.web-application-type=none --spring.flyway.enabled=true --spring.flyway.baseline-on-migrate=false'
```

Si una migración pendiente intenta crear una columna o un índice que ya existe, compara el esquema con el historial de Flyway antes de hacer cambios. Conserva los archivos de las migraciones que ya se distribuyeron para que sus sumas de verificación sigan coincidiendo entre equipos.

## Actualizar una base heredada

Detén My Home, genera un respaldo y ensaya en una copia restaurada. Para una base con tablas existentes y sin historial de Flyway, ejecuta la migración con línea base 0 sobre la base elegida. La versión 0 permite que Flyway aplique las migraciones desde V1.

**Windows con PowerShell**

```powershell
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.arguments=--spring.main.web-application-type=none --spring.flyway.enabled=true --spring.flyway.baseline-on-migrate=true --spring.flyway.baseline-version=0'
```

**Linux o macOS**

```sh
sh ./mvnw spring-boot:run '-Dspring-boot.run.arguments=--spring.main.web-application-type=none --spring.flyway.enabled=true --spring.flyway.baseline-on-migrate=true --spring.flyway.baseline-version=0'
```

Usa la línea base 0 solo para bases heredadas sin historial.

V1 agrega las relaciones de propiedad, visitas y reseñas sin deducir identidades a partir de nombres, DNI ni correo. Conserva las opiniones antiguas fuera de publicación cuando carecen de autor por ID. También conserva el promedio anterior en `promedio_resenas_legado` y los detalles históricos de visitas y mascotas.

Si Flyway detecta correos normalizados repetidos o turnos activos duplicados, la transacción de V1 se revierte. Revisa el error y concilia los datos en la copia de ensayo. PostgreSQL puede emitir avisos informativos por las tablas o columnas que V1 encuentra al usar `IF NOT EXISTS`. Comprueba que la salida termine con la versión vigente aplicada, actualmente V31.

Al ensayar V11 → V12 sobre una copia, ejecuta [la consulta de solapamientos](auditar_solapamientos_visitas.sql). Devuelve los identificadores, horarios de Lima y el recurso compartido de cada par de visitas confirmadas que se cruzan. La columna `hay_visita_futura` permite priorizar las citas aún programadas. V12 conserva los cruces heredados y la aplicación tiene en cuenta sus horas al ofrecer nuevas reservas. Las reservas de la aplicación bloquean el inmueble y las dos cuentas antes de comprobar los intervalos. [Bloqueos por fila en PostgreSQL](https://www.postgresql.org/docs/18/explicit-locking.html#LOCKING-ROWS)

## Recuperar un administrador heredado

Para recuperar una cuenta administrativa marcada como `REQUIERE_RESTABLECIMIENTO`, usa `MYHOME_CUENTA_ACCION=recuperar-admin` con el correo de la cuenta existente y una nueva contraseña. Puedes seguir el ejemplo de [mantenimiento local](../src/main/README.md#crear-el-administrador-o-restablecer-una-cuenta) y omitir la variable de DNI. La operación comprueba el rol y el estado antes de actualizar la contraseña y activar la cuenta.

## Comprobar las migraciones en PostgreSQL temporal

El [verificador de PostgreSQL](../scripts/pruebas_postgresql.py) crea un clúster temporal en el equipo, ejecuta la suite de integración y lo detiene al terminar. Usa Python 3, JDK 21 y los binarios de PostgreSQL 18. [Instrucciones de ejecución](../src/test/GUIA-DE-PRUEBAS.md#suite-completa-con-postgresql-18)
