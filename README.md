# My Home

Plataforma de búsqueda de vivienda, publicaciones, visitas y reseñas para San Juan de Lurigancho. Backend Java 21, Spring Boot 4.1.2, Spring MVC, Thymeleaf, Spring Data JPA y PostgreSQL 18.

## Plataforma y herramientas

Spring Boot 4.1.2 es la versión estable seleccionada tras consultar la [documentación oficial](https://docs.spring.io/spring-boot/system-requirements.html). Las versiones de sus dependencias se administran desde el BOM de Spring Boot:

| Componente | Versión |
| --- | --- |
| JDK de compilación y ejecución | 21; verificado con 21.0.12. |
| PostgreSQL | 18; verificado con el servidor 18.6 instalado. |
| Spring Boot | 4.1.2. |
| Spring Framework / Spring Security | 7.0.10 / 7.1.2. |
| Hibernate ORM | 7.4.13.Final. |
| Jackson | 3.1.7. |
| Flyway | 12.4.0, con módulo específico para PostgreSQL. |
| Controlador JDBC PostgreSQL | 42.7.14. |
| Maven | 3.6.3 o posterior. |

Maven exige JDK 21 y genera bytecode Java 21. Para seleccionar el JDK instalado en esta máquina, sin modificar la configuración global de Windows:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.12'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
java -version
mvn -version
```

Adaptar la ruta si el JDK 21 está en otro directorio. El iniciador comprueba que JAVA_HOME corresponde a JDK 21. NetBeans ejecuta con el mismo Java que utiliza Maven. El verificador PostgreSQL también rechaza un JDK de otra versión o binarios PostgreSQL que no sean de la rama 18.

Esta primera reparación conserva los archivos de interfaz y separa el backend en cuentas, seguridad, inmuebles, visitas y reseñas. No crea cuentas demostrativas ni modifica datos de negocio durante el arranque normal.

## Configurar la conexión

Copiar `application-local.example.properties` a `application-local.properties` y completar la conexión local. El archivo privado está excluido de Git. También pueden utilizarse estas variables:

| Variable | Uso |
| --- | --- |
| `MYHOME_DB_URL` | URL JDBC de la base My Home. |
| `MYHOME_DB_USUARIO` | Cuenta PostgreSQL; valor predeterminado `myhome_app`. |
| `MYHOME_DB_CLAVE` | Contraseña local, sin valor predeterminado. |
| `MYHOME_PUERTO` | Puerto HTTP; predeterminado 8080. |
| `MYHOME_DIRECCION` | Dirección de escucha; predeterminada 127.0.0.1. |
| `MYHOME_ORIGEN_PUBLICO` | Origen HTTPS exacto si se utiliza proxy; sin ruta ni barra final. |
| `MYHOME_HTTPS` | `true` para enviar la cookie de sesión exclusivamente por HTTPS. |

La configuración del archivo privado tiene prioridad sobre los valores de `application.properties`. Los argumentos de arranque tienen prioridad sobre ambos. Para operar, usar una cuenta con permisos limitados; la aplicación no necesita ser superusuario. La cuenta utilizada al migrar sí requiere permisos para crear y modificar los objetos de su esquema.

El iniciador `.bat` informa si el puerto está ocupado. No termina procesos Java ni procesos ajenos para liberarlo. Para compartir una demostración fuera del equipo hay que configurar expresamente la dirección, el origen y la protección del despliegue.

## Migrar una base nueva o heredada

La configuración normal utiliza `ddl-auto=validate` y no activa Flyway automáticamente. Antes de migrar una instalación existente, detener su servidor y generar un respaldo verificable. Ensayar primero sobre una copia restaurada. La fuente única del esquema está en `src/main/resources/db/migration/` y en la migración Java V2.

Construir el ejecutable:

```powershell
mvn clean package -DskipTests
```

Para una base vacía, ejecutar desde la raíz del proyecto:

```powershell
java -jar target/myhome-sjl-1.0.0-FINAL.jar --spring.main.web-application-type=none --spring.flyway.enabled=true
```

Para una base heredada que todavía no tiene historial de Flyway, después del respaldo y ensayo:

```powershell
java -jar target/myhome-sjl-1.0.0-FINAL.jar --spring.main.web-application-type=none --spring.flyway.enabled=true --spring.flyway.baseline-on-migrate=true --spring.flyway.baseline-version=0
```

La línea base 0 permite ejecutar V1, en lugar de darla por aplicada. No conservar esa opción como configuración general. Al finalizar, Flyway deja las versiones 1 y 2 registradas y el proceso sin servidor HTTP termina. El arranque normal comprueba que ambas migraciones estén aplicadas.

Si la base PostgreSQL 18 ya tiene V1 y V2 aplicadas, la actualización a Spring Boot 4.1.2 no requiere volver a ejecutarlas. En el ensayo sobre una base creada con el JAR de Boot 3.2.5, el nuevo Flyway validó las migraciones existentes y el arranque conservó las filas de negocio.

V1 incorpora relaciones persistentes, importes decimales, restricciones de reservas y campos de revisión. No asigna inquilinos o propietarios por semejanza de nombre, DNI o correo. Un conflicto de integridad, como reservas activas duplicadas o correos normalizados repetidos, detiene la migración y revierte V1; hay que conciliarlo en la copia antes de continuar. No se borran filas para superar la migración.

V2 convierte las contraseñas existentes que puedan recuperarse de su columna antigua y deja esa columna en NULL. Las credenciales inválidas o compartidas y las cuentas administrativas heredadas necesitan restablecimiento local. Las cuentas inactivas no se activan por una migración. No existe contraseña de respaldo.

Las opiniones heredadas sin un autor por ID se conservan fuera de la publicación. El promedio anterior del inmueble se conserva en `promedio_resenas_legado`; el promedio visible pasa a derivarse de las opiniones acreditadas y publicadas. Los detalles históricos de visitas y mascotas se mantienen.

## Crear el administrador o restablecer una cuenta

La herramienta de mantenimiento solo funciona sin servidor HTTP y requiere acceso local a la configuración de base de datos. No hay registro administrativo público.

Ejemplo PowerShell para crear el primer administrador; introducir valores propios en las preguntas:

```powershell
$env:MYHOME_CUENTA_ACCION = 'crear-admin'
$env:MYHOME_CUENTA_CORREO = Read-Host 'Correo del administrador'
$env:MYHOME_CUENTA_NOMBRE = Read-Host 'Nombre completo'
$env:MYHOME_CUENTA_DNI = Read-Host 'DNI de ocho digitos'
$claveCuenta = Read-Host 'Nueva contraseña' -AsSecureString
$env:MYHOME_CUENTA_CLAVE = [System.Net.NetworkCredential]::new('', $claveCuenta).Password
try {
    java -jar target/myhome-sjl-1.0.0-FINAL.jar --spring.profiles.active=mantenimiento --spring.main.web-application-type=none
} finally {
    Remove-Item Env:MYHOME_CUENTA_CLAVE
    $claveCuenta = $null
}
```

Para una cuenta existente, usar `MYHOME_CUENTA_ACCION=restablecer`, su correo y una nueva contraseña; nombre y DNI no son necesarios. La herramienta conserva su rol, actualiza el hash y activa la cuenta. No escribir la contraseña en un argumento de consola, en un ejemplo versionado o en un registro.

Las claves nuevas necesitan al menos ocho caracteres y hasta 72 bytes UTF-8. Se utiliza bcrypt con coste 12 y sal aleatoria. Las cuentas públicas solo pueden registrarse como inquilino o propietario. El rol REPRESENTANTE conserva sus datos existentes, pero su recorrido específico sigue pendiente de definición.

## Ejecutar

Con la conexión configurada y las migraciones aplicadas, abrir `INICIAR_APP_MY_HOME.bat`. También puede ejecutarse desde la raíz con Maven.

```powershell
mvn spring-boot:run
```

También puede ejecutarse el JAR generado. La dirección predeterminada es [My Home local](http://localhost:8080). El catálogo estará vacío en una instalación nueva; registrar cuentas y publicar desde ellas. Un administrador debe aprobar el inmueble antes de que acepte visitas.

### Resolver problemas de arranque

- Si falla la conexión, comprobar que el servicio PostgreSQL 18 esté iniciado y que la URL del archivo privado incluya el prefijo JDBC, por ejemplo `jdbc:postgresql://127.0.0.1:5432/myhome_sjl`.
- Si PostgreSQL rechaza la contraseña, verificar que las credenciales sean las de un rol del servidor configurado. La contraseña de una cuenta de My Home pertenece al inicio de sesión web.
- Si falta el historial de Flyway o alguna de las migraciones V1 y V2, seguir el procedimiento de [migración](#migrar-una-base-nueva-o-heredada). Una base con tablas existentes y sin historial se trata como heredada y requiere respaldo y ensayo antes de utilizar la línea base 0.

## Controles del backend

Las escrituras utilizan objetos de entrada específicos. Identificadores de cuenta, propietario, sello y promedio no son campos editables desde el registro o la publicación. La identidad de inquilinos y autores se obtiene de la cuenta autenticada. Los paneles y acciones privadas se limitan por identificadores persistentes.

Las reservas del mismo inmueble y turno se serializan mediante una transacción y bloqueo del inmueble, con una restricción adicional en PostgreSQL. Un reenvío del mismo usuario devuelve su cita existente. Cancelar conserva estado, actor y fecha; el GET de cancelación está bloqueado. Rechazar un inmueble tampoco elimina sus visitas ni opiniones.

Los formularios existentes se conservan. Las solicitudes de modificación necesitan un origen exacto comprobado mediante Origin o Referer, o un token CSRF válido de Spring Security. Origen ausente, nulo, diferente o metadatos de otro sitio no habilitan la excepción por mismo origen. Los clientes programáticos pueden obtener un token en `GET /sesion/csrf`, conservar su cookie y enviar la cabecera indicada. El criterio de origen sigue la [guía de OWASP sobre CSRF](https://cheatsheetseries.owasp.org/cheatsheets/Cross-Site_Request_Forgery_Prevention_Cheat_Sheet.html#using-standard-headers-to-verify-origin).

El enlace GET de cierre de sesión se conserva transitoriamente para mantener el HTML intacto: también exige origen interno comprobado o token. No acepta un cierre desde un sitio externo. Cuando se autorice trabajar en la interfaz, debe sustituirse por un formulario POST con token. La aplicación no confía automáticamente en cabeceras Forwarded de un proxy.

Los textos del mapa se codifican al serializarse para el popup heredado y la proyección JSON omite datos privados. Los valores usados directamente por Thymeleaf mantienen su escape habitual. No se modificó HTML, CSS ni JavaScript.

## Operaciones administrativas nuevas sin pantalla

Son POST de formulario y necesitan una sesión ADMIN y la protección CSRF anterior:

| Ruta | Parámetros | Resultado |
| --- | --- | --- |
| `/admin/inmuebles/asignar` | `idInmueble`, `idPropietario` | Concilia un inmueble heredado sin titular; vuelve a pendiente y exige nueva revisión. |
| `/admin/resenas/acreditar` | `idInmueble`, `idInquilino`, `codigoContrato`, `observacion` | Registra quién acreditó manualmente una relación de arrendamiento y su sustento. |

La acreditación exige que la administración haya comprobado la relación por fuera del sistema; no consulta automáticamente SUNARP ni valida un archivo. El código de contrato introducido por un usuario no acredita nada por sí solo. Después de acreditarse, la persona autorizada puede publicar una opinión con sus seis notas entre uno y cinco. La moderación conserva la opinión fuera de publicación y recalcula el promedio.

## Pruebas

Pruebas rápidas, aisladas en H2:

```powershell
mvn test
```

La ejecución H2 omite deliberadamente los casos que requieren PostgreSQL. Para verificar también esquema, restricciones, concurrencia, migración heredada, reversión y mantenimiento local:

```powershell
python scripts/pruebas_postgresql.py --binarios 'C:\Program Files\PostgreSQL\18\bin' --jdk 'C:\Program Files\Java\jdk-21.0.12'
```

Adaptar las rutas a los binarios instalados. El script crea su propio clúster dentro de `target`, con bases ficticias, un puerto temporal y escucha exclusiva en 127.0.0.1. No utiliza la conexión operativa, no necesita su contraseña y detiene su servidor en `finally`. La autenticación trust solo pertenece a ese clúster temporal. Los informes y datos quedan en `target`, excluido de Git.

## Trabajo pendiente

La agenda conserva por compatibilidad los cuatro turnos semanales del formulario actual. Ya impide reservas duplicadas del mismo turno, pero todavía necesita una fecha de calendario concreta para distinguir semanas. La migración de ese recorrido requiere coordinar el formulario en una siguiente etapa.

También quedan la pantalla de acreditación y conciliación, expedientes con archivos privados, historial detallado de decisiones, paginación del catálogo y revisión visual. El HTML de 1618 líneas se mantuvo intacto por la instrucción de priorizar backend. Esta entrega no supone una autorización ni una validación de despliegue público.
