# Base de datos de My Home

- [V1, esquema base en SQL](migration/V1__consolidar_estructura.sql). Maven incorpora las migraciones SQL al JAR para que las ejecute Flyway.
- [V2, migración de credenciales](../src/main/java/db/migration/V2__SanearCredenciales.java). Convierte las claves heredadas a bcrypt cuando corresponde y vacía la columna antigua. Las cuentas administrativas heredadas y las claves inválidas o compartidas requieren restablecimiento.
- [V3, calendario de visitas](migration/V3__calendarizar_visitas.sql). Añade una fecha al turno y evita dobles reservas por inmueble o visitante. Las citas antiguas conservan el texto de su horario en el historial.
- [Esquema original de PostgreSQL 16](legado/script_bd_myhome_postgresql16.sql). Contiene las siete definiciones de tablas recuperadas del historial. Se usa para probar la migración desde el esquema anterior y se comparte sin registros ni credenciales.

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

Completa [la conexión local](../README.md#configurar-la-conexión) con la clave del rol. Si elegiste otro puerto al instalar PostgreSQL, usa el mismo puerto en `psql` y en la URL JDBC. El rol dueño de la base puede aplicar las migraciones.

Desde la raíz, usa el wrapper para aplicar las migraciones hasta V3. Flyway prepara las tablas y registra cada versión en `flyway_schema_history`. El proceso termina al completar la preparación.

**Windows con PowerShell**

```powershell
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.arguments=--spring.main.web-application-type=none --spring.flyway.enabled=true --spring.flyway.baseline-on-migrate=false'
```

**Linux o macOS**

```sh
sh ./mvnw spring-boot:run '-Dspring-boot.run.arguments=--spring.main.web-application-type=none --spring.flyway.enabled=true --spring.flyway.baseline-on-migrate=false'
```

Vuelve al [arranque de la aplicación](../README.md#arranque-local) para abrir My Home. El catálogo inicia vacío. Crea cuentas desde el registro y, cuando necesites revisar publicaciones, [crea un administrador](../README.md#crear-el-administrador-o-restablecer-una-cuenta).

## Actualizar una base que ya usa Flyway

Detén My Home y respalda la base. Con la conexión habitual, ejecuta el comando de migración de [la instalación nueva](#crear-una-instalación-nueva) para tu sistema, con `baseline-on-migrate=false`. Flyway conservará el historial y ejecutará las versiones pendientes. Después de confirmar que V3 se aplicó, arranca My Home normalmente.

## Actualizar una base heredada

Detén My Home, genera un respaldo y ensaya en una copia restaurada. Para una base con tablas existentes y sin historial de Flyway, ejecuta la migración con línea base 0 sobre la base elegida. La versión 0 permite que Flyway aplique V1, V2 y V3.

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

Si Flyway detecta correos normalizados repetidos o turnos activos duplicados, la transacción de V1 se revierte. Revisa el error y concilia los datos en la copia de ensayo. PostgreSQL puede emitir avisos informativos por las tablas o columnas que V1 encuentra al usar `IF NOT EXISTS`. Comprueba que la salida termine con V3 aplicada.
