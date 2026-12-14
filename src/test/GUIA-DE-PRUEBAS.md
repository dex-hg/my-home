# Guía de pruebas de My Home

Ejecuta los comandos desde la raíz de My Home. Usa JDK 21 en todos los recorridos. Para las pruebas con PostgreSQL necesitas los binarios de PostgreSQL 18 y, si usas el verificador temporal, Python 3. Maven Wrapper selecciona la versión de Maven del proyecto. La primera compilación puede necesitar Internet para descargar el wrapper y sus dependencias.

| Objetivo | Opción |
| --- | --- |
| Revisar el backend y las vistas rápidamente | Suite Maven con H2 en memoria. |
| Revisar migraciones, consultas, arranque y concurrencia con PostgreSQL | Verificador con un clúster temporal propio. |
| Recorrer el sistema desde el navegador | Base local de ensayo con datos ficticios. |
| Probar la aplicación que se va a distribuir | Empaquetado Maven y arranque del JAR o del contenedor. |

## Verificar las herramientas

| Comprobación | Windows PowerShell | Linux o macOS |
| --- | --- | --- |
| Java que usa Maven | `.\mvnw.cmd -v` | `sh ./mvnw -v` |
| Python | `python --version` | `python3 --version` |
| PostgreSQL desde el `PATH` | `postgres --version` | `postgres --version` |

La primera salida debe indicar Java 21. En Windows, si el wrapper no encuentra el JDK, indica su carpeta en `JAVA_HOME`. En Linux o macOS puedes usar `export JAVA_HOME=/ruta/al/jdk-21`. Para revisar PostgreSQL en Windows cuando está fuera del `PATH`, ejecuta `& 'C:\Program Files\PostgreSQL\18\bin\postgres.exe' --version` o usa la ruta de tu instalación.

## Pruebas automatizadas con H2

Ejecuta Maven en una terminal sin `MYHOME_PRUEBAS_URL` ni `MYHOME_LEGADO_URL`. Las pruebas de backend usan H2 en memoria y las que requieren PostgreSQL se omiten en este modo. Puedes probar las vistas, los controladores y las reglas de negocio sin arrancar el servidor ni configurar claves de proveedores externos.

| Opción | Windows PowerShell | Linux o macOS |
| --- | --- | --- |
| Ejecutar la suite | `.\mvnw.cmd test` | `sh ./mvnw test` |
| Recompilar y probar desde cero | `.\mvnw.cmd clean test` | `sh ./mvnw clean test` |
| Probar y empaquetar el JAR | `.\mvnw.cmd verify` | `sh ./mvnw verify` |
| Ejecutar una clase | `.\mvnw.cmd '-Dtest=FavoritosWebTest' test` | `sh ./mvnw '-Dtest=FavoritosWebTest' test` |
| Ejecutar varios grupos | `.\mvnw.cmd '-Dtest=FavoritosWebTest,BusquedasGuardadasWebTest' test` | `sh ./mvnw '-Dtest=FavoritosWebTest,BusquedasGuardadasWebTest' test` |
| Ejecutar un método | `.\mvnw.cmd '-Dtest=FavoritosWebTest#descargaLaTablaDeTresFavoritosEnElOrdenSeleccionado' test` | `sh ./mvnw '-Dtest=FavoritosWebTest#descargaLaTablaDeTresFavoritosEnElOrdenSeleccionado' test` |
| Ejecutar por patrón | `.\mvnw.cmd '-Dtest=*WebTest' test` | `sh ./mvnw '-Dtest=*WebTest' test` |
| Compilar en una carpeta propia | `.\mvnw.cmd '-Dmyhome.directorio.compilacion=target/pruebas-locales' test` | `sh ./mvnw '-Dmyhome.directorio.compilacion=target/pruebas-locales' test` |

Puedes añadir `-B --no-transfer-progress` para una salida más compacta, `-e` para ver la traza de un error de Maven y `-o` para trabajar sin red cuando el wrapper y las dependencias ya estén en caché. `clean` elimina el directorio de compilación y los informes que contiene. Maven Surefire escribe los informes por clase en `target/surefire-reports` o en `surefire-reports` dentro de la carpeta de compilación seleccionada. [Código de las pruebas](java/pe/utp/myhome/)

Algunos filtros para recorrer cada área mediante `-Dtest` son `NavegacionCatalogoTest,FichaViviendaWebTest` para catálogo y costos, `ReglasSeguridadTest,ProteccionSolicitudesTest` para permisos y formularios, `DisponibilidadVisitasTest,VisitasProtegidasTest` para visitas y `MensajesChatWebTest,RegistroAlquilerWebTest` para chat y alquileres. Puedes listar todas las clases con `rg --files src/test/java -g '*Test.java'`.

## Suite completa con PostgreSQL 18

El verificador crea bases limpias y un esquema heredado dentro de un clúster temporal en `127.0.0.1`. Activa los casos que requieren PostgreSQL, aplica sus migraciones y detiene el servidor al terminar. Ejecútalo con tu usuario local. El script configura por su cuenta `MYHOME_PRUEBAS_URL` y `MYHOME_LEGADO_URL`.

**Windows PowerShell**

```powershell
python scripts/pruebas_postgresql.py --help
python scripts/pruebas_postgresql.py
python scripts/pruebas_postgresql.py --binarios 'C:\Program Files\PostgreSQL\18\bin'
python scripts/pruebas_postgresql.py --binarios 'C:\Program Files\PostgreSQL\18\bin' --jdk 'C:\ruta\al\jdk-21'
```

**Linux o macOS**

```bash
python3 scripts/pruebas_postgresql.py --help
python3 scripts/pruebas_postgresql.py
python3 scripts/pruebas_postgresql.py --binarios "$(pg_config --bindir)" --jdk /ruta/al/jdk-21
```

Ejecuta la variante que se ajuste a tu instalación. Sin opciones, el script detecta PostgreSQL en el `PATH` y busca el JDK del entorno. `--binarios` recibe la carpeta `bin` de PostgreSQL 18 y `--jdk` la raíz del JDK 21. Si `pg_config` corresponde a otra versión instalada, indica la carpeta `bin` de PostgreSQL 18 directamente.

La ruta de `resultado.json` aparece en consola. Dentro de `target/postgresql-pruebas-*` encontrarás ese resumen, `verificacion.log`, `servidor.log` y los informes `compilacion/surefire-reports`. Revisa `failures`, `errors` y `skipped` por suite, y comprueba que `servidor_temporal_detenido` sea `true`. [Código del verificador](../../scripts/pruebas_postgresql.py)

## Pruebas en el navegador

### Preparar una base local

1. Crea una base de ensayo, por ejemplo `myhome_demo`, con un rol dueño del esquema y contraseña propia. Configura la conexión local para esa base. [Instalación de PostgreSQL](../../db/README.md#crear-una-instalación-nueva) · [Configuración local](../../config/README.md#preparar-la-carpeta-config)
2. Inicia una vez con el perfil Maven `desarrollo` para que Flyway aplique las migraciones. Si el puerto está ocupado, ajusta `MYHOME_PUERTO` en el entorno o `server.port` en tu configuración. Detén la aplicación con `Ctrl+C` antes de cargar los datos.

   | Sistema | Comando de arranque |
   | --- | --- |
   | Windows PowerShell | `.\mvnw.cmd -Pdesarrollo spring-boot:run` |
   | Linux o macOS | `sh ./mvnw -Pdesarrollo spring-boot:run` |

3. Carga los datos ficticios con `psql` o ejecuta el SQL completo desde Query Tool de pgAdmin. Sustituye `myhome_app`, `myhome_demo` y el puerto por los de tu base de ensayo. El indicador `-W` solicita la contraseña del rol de PostgreSQL.

   ```powershell
   & 'C:\Program Files\PostgreSQL\18\bin\psql.exe' -h 127.0.0.1 -p 5432 -U myhome_app -d myhome_demo -W -v ON_ERROR_STOP=1 -f .\db\datos_prueba.sql
   ```

   ```sh
   psql -h 127.0.0.1 -p 5432 -U myhome_app -d myhome_demo -W -v ON_ERROR_STOP=1 -f db/datos_prueba.sql
   ```

4. Vuelve a iniciar la aplicación y abre `http://127.0.0.1:8080` o el puerto elegido. [Cuentas y escenarios de demostración](../../db/DATOS-PRUEBA.md)

### Asignar una contraseña propia a una cuenta de ensayo

Con la aplicación detenida y la conexión apuntando a la base de ensayo, ejecuta `restablecer` para una cuenta ficticia existente. Al terminar, inicia de nuevo la aplicación con el perfil `desarrollo`. [Mantenimiento de cuentas](../main/README.md#crear-el-administrador-o-restablecer-una-cuenta)

**Windows PowerShell**

```powershell
$env:MYHOME_CUENTA_ACCION = 'restablecer'
$env:MYHOME_CUENTA_CORREO = Read-Host 'Correo de la cuenta de ensayo'
try {
    $env:MYHOME_CUENTA_CLAVE = [System.Net.NetworkCredential]::new(
        '', (Read-Host 'Nueva contraseña' -AsSecureString)
    ).Password
    .\mvnw.cmd spring-boot:run '-Dspring-boot.run.arguments=--spring.profiles.active=mantenimiento --spring.main.web-application-type=none'
} finally {
    Remove-Item Env:MYHOME_CUENTA_ACCION, Env:MYHOME_CUENTA_CORREO, Env:MYHOME_CUENTA_CLAVE -ErrorAction SilentlyContinue
}
```

**Linux o macOS con Bash**

```bash
(
    export MYHOME_CUENTA_ACCION=restablecer
    read -rp 'Correo de la cuenta de ensayo: ' MYHOME_CUENTA_CORREO
    read -rsp 'Nueva contraseña: ' MYHOME_CUENTA_CLAVE
    printf '\n'
    export MYHOME_CUENTA_CORREO MYHOME_CUENTA_CLAVE
    sh ./mvnw spring-boot:run '-Dspring-boot.run.arguments=--spring.profiles.active=mantenimiento --spring.main.web-application-type=none'
)
```

### Recorridos funcionales

| Área | Resultado esperado |
| --- | --- |
| Acceso y cuenta | Iniciar sesión, abrir el panel del rol y salir. Abrir una ruta privada desde una ventana sin sesión lleva al ingreso. |
| Catálogo y búsquedas | Aplicar filtros, alternar lista y mapa, abrir una ficha y volver con los filtros activos. Guardar una búsqueda y abrirla desde el panel. |
| Favoritos y PDF | Guardar tres anuncios, compararlos y descargar la tabla. Quitar un favorito y comprobar el cambio desde otra sesión de la misma cuenta. |
| Publicaciones y administración | Editar ficha, ubicación y archivos de una publicación de ensayo. Revisarla desde administración, consultar su historial y comprobar cuándo aparece en el catálogo. |
| Visitas, chat y alquiler | Reservar un turno libre como inquilino, comprobar el aviso del propietario, intercambiar mensajes y revisar una propuesta de alquiler y su registro. |
| Permisos y notificaciones | Abrir una notificación propia, comprobar el estado de lectura y revisar desde dos cuentas que cada una vea sus visitas, conversaciones, favoritos y avisos. |

### Comparar tres favoritos y descargar el PDF

1. Inicia sesión en una cuenta de ensayo y guarda tres anuncios distintos desde el catálogo. Abre **Favoritos > Comparar anuncios**.
2. Compara primero uno o dos anuncios. La tabla se muestra y el enlace de descarga aparece al aplicar una selección de tres.
3. Selecciona los tres en un orden que puedas reconocer, pulsa **Comparar** y usa **Descargar PDF**. El navegador guarda `comparacion-inmuebles-my-home.pdf`. Puedes activar el enlace con `Tab` y `Enter`.
4. Abre el PDF. Revisa el orden de las columnas y sus siete filas, incluidos los importes en soles, los valores por confirmar y las normas de convivencia. En una pantalla estrecha, la tabla se puede desplazar horizontalmente y el enlace sigue visible en el encabezado.
5. Ve a la última página. Revisa el propietario o representante, la zona, la dirección de referencia, las características y los gastos y servicios de cada inmueble. El bloque final muestra nombre, perfil, correo y, si está registrado, teléfono de la cuenta con la que exportaste.
6. Cambia uno de los anuncios desde la cuenta propietaria a pausado o alquilado y vuelve a abrir la comparación original. La columna conserva el título guardado, muestra **No disponible** y presenta **Sin datos** en sus filas. Su ficha final conserva el título guardado y el aviso. Prueba el enlace desde otra cuenta sin esos favoritos para confirmar que se rechaza la descarga.

La última página usa A4 horizontal en una comparación habitual y A3 horizontal si el detalle necesita más espacio. Si tienes Poppler, ejecuta `pdfinfo -box comparacion-inmuebles-my-home.pdf` para ver el formato y número de páginas, o `pdftoppm -r 120 -png comparacion-inmuebles-my-home.pdf comparacion` para generar una imagen por página. Ejecuta esos comandos en la carpeta donde guardaste el PDF.

Puedes comprobar la redirección al ingreso sin usar una cuenta con `curl.exe -sS -D - -o NUL http://127.0.0.1:8080/favoritos/comparar.pdf` en Windows o `curl -sS -D - -o /dev/null http://127.0.0.1:8080/favoritos/comparar.pdf` en Linux o macOS. La respuesta debe redirigir a `/?vista=login`.

### Correo, DNI y moderación

| Área | Filtro para Maven | Opción en la aplicación local |
| --- | --- | --- |
| Registro y DNI | `VerificadorDniTest,CuentasSegurasTest` | Usa credenciales propias de IntiFact y datos de prueba autorizados para el alta. [Configuración de IntiFact](../../config/README.md#intifact-para-verificar-el-dni) |
| Correo, códigos y recuperación | `CorreoTransaccionalTest,SeguridadCorreoTest` | Usa un buzón controlado con Mailjet o un receptor local de `POST /emails` con `MYHOME_CORREO_CAPTURA_URL`. La suite PostgreSQL incluye los casos de `RestablecimientoContrasenaWebTest` y `AvisosCorreoTest`. [Configuración de correo](../../config/README.md#configurar-el-correo) |
| Fotos y sustentos | `ArchivosAnunciosTest,ProcesadorFotosTest,ClienteGeminiTest` | Prueba con archivos ficticios y revisión humana en modo `mesa`. Para revisar la integración puedes configurar un receptor local con `MYHOME_GEMINI_CAPTURAURL` y el modo correspondiente. [Configuración de Gemini](../../config/README.md#gemini-para-la-revisión-de-anuncios) |

## Comprobar el empaquetado y el arranque

Tras preparar la base de ensayo, ejecuta `verify` para empaquetar con las pruebas H2 o `-DskipTests package` para generar el JAR cuando ya comprobaste la suite. Usa la misma configuración de conexión local al arrancarlo.

| Sistema | Empaquetar | Arrancar el JAR |
| --- | --- | --- |
| Windows PowerShell | `.\mvnw.cmd verify` | `java -jar .\target\myhome-sjl-1.0.0-FINAL.jar` |
| Linux o macOS | `sh ./mvnw verify` | `java -jar target/myhome-sjl-1.0.0-FINAL.jar` |

Confirma la salida de `java -version` para el proceso que arranca el JAR. Si también quieres revisar el empaquetado del contenedor, usa Docker con una base de ensayo accesible desde la red del contenedor. Prepara `.env.pruebas-docker` con `MYHOME_DB_URL`, `MYHOME_DB_USUARIO` y `MYHOME_DB_CLAVE` para esa base.

```sh
docker build -t my-home:pruebas .
docker run --rm -p 127.0.0.1:8080:10000 --env-file .env.pruebas-docker my-home:pruebas
```

El Dockerfile construye la imagen con las pruebas desactivadas. Después del arranque del JAR o del contenedor, abre el catálogo y repite el recorrido del comparador para comprobar también la descarga en el paquete final.
