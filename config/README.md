# Variables de entorno de My Home

Para arrancar My Home necesitas JDK 21 y acceso a PostgreSQL 18. Para crear usuarios también necesitas un token de APIs Perú. Resend habilita el envío de correo y Gemini puede asistir a la Mesa de Validación.

## Preparar la carpeta `config/`

Desde la raíz del proyecto, crea tu archivo privado a partir de la [plantilla versionada](application-local.example.properties). Estos comandos conservan el archivo si ya lo creaste.

**Windows con PowerShell**

```powershell
if (-not (Test-Path -LiteralPath 'config/application-local.properties')) {
    Copy-Item -LiteralPath 'config/application-local.example.properties' -Destination 'config/application-local.properties'
}
```

**Linux o macOS**

```sh
test -e config/application-local.properties ||
    cp config/application-local.example.properties config/application-local.properties
```

Abre `config/application-local.properties` y guárdalo en UTF-8. Escribe cada propiedad con el formato `propiedad=valor`, sin comillas. Sustituye `REEMPLAZA_CON_LA_CLAVE_DE_TU_ROL` por tu contraseña de PostgreSQL y ajusta la URL o el usuario si elegiste otros valores.

```properties
spring.datasource.url=jdbc:postgresql://127.0.0.1:5432/myhome_sjl
spring.datasource.username=myhome_app
spring.datasource.password=REEMPLAZA_CON_LA_CLAVE_DE_TU_ROL
```

Para usar variables de entorno, conserva en el archivo las referencias `${VARIABLE:valor_predeterminado}` de la plantilla. Por ejemplo, `spring.datasource.password=${MYHOME_DB_CLAVE:}` toma la clave del entorno y usa un valor vacío si falta. Define las variables en la misma terminal desde la que arrancas My Home. Si utilizas un archivo `.env`, exporta sus variables al proceso antes del arranque.

```powershell
$env:MYHOME_DB_CLAVE = [System.Net.NetworkCredential]::new(
    '', (Read-Host 'Contraseña del rol PostgreSQL' -AsSecureString)
).Password
```

Git ignora `config/application-local.properties`. Puedes comprobarlo con `git check-ignore -- config/application-local.properties`. Guarda tus credenciales en esa copia privada o en el entorno del proceso. Si también tienes un `application-local.properties` en la raíz, el de `config/` prevalece sobre él. Los argumentos de arranque `--propiedad=valor` tienen prioridad sobre los archivos. [Configuración externa de Spring Boot](https://docs.spring.io/spring-boot/reference/features/external-config.html)

## PostgreSQL y arranque

Crea tu base local y un rol con contraseña según la guía de PostgreSQL de My Home. En `psql`, `\password myhome_app` te pide la contraseña del rol sin mostrarla. Usa el host, puerto y nombre de tu base para formar la URL JDBC. La clave del rol PostgreSQL es independiente de las contraseñas de las cuentas web. [Crear una instalación nueva](../db/README.md#crear-una-instalación-nueva)

| Variable | Propiedad o ajuste | Valor que debes usar |
| --- | --- | --- |
| `MYHOME_DB_URL` | `spring.datasource.url` | URL JDBC de tu base. Predeterminado `jdbc:postgresql://127.0.0.1:5432/myhome_sjl`. |
| `MYHOME_DB_USUARIO` | `spring.datasource.username` | Rol de PostgreSQL con acceso a la base. Predeterminado `myhome_app`. Para migrar, el rol debe poder modificar el esquema. |
| `MYHOME_DB_CLAVE` | `spring.datasource.password` | Contraseña propia del rol. El valor predeterminado está vacío. |
| `JAVA_HOME` | Entorno de Maven | Ruta de la carpeta del JDK 21 que contiene `bin`. En Windows, el wrapper puede detectar un JDK 21 instalado. |
| `MYHOME_MIGRAR` | `spring.flyway.enabled` | `false` por defecto. Con `true`, Flyway aplica migraciones al arrancar. |
| `MYHOME_BASELINE` | `spring.flyway.baseline-on-migrate` | `false` por defecto. Usa `true` solo siguiendo el procedimiento para una base con tablas y sin historial de Flyway. |

Para desarrollar, ejecuta el comando de tu sistema desde la raíz del proyecto. El perfil Maven `desarrollo` pasa los argumentos que activan las migraciones y dejan desactivada la línea base, por encima de `MYHOME_MIGRAR` y `MYHOME_BASELINE`. Si reutilizas una base heredada, sigue primero su procedimiento de actualización. [Actualizar una base heredada](../db/README.md#actualizar-una-base-heredada)

| Sistema | Comando |
| --- | --- |
| Windows con PowerShell | `.\mvnw.cmd -Pdesarrollo clean spring-boot:run` |
| Linux o macOS | `sh ./mvnw -Pdesarrollo clean spring-boot:run` |

Cuando Spring confirme el arranque, abre My Home en el puerto configurado. Reinicia la aplicación después de cambiar el archivo o las variables. [My Home con el puerto predeterminado](http://127.0.0.1:8080)

### Acceso web y proxy

| Variable | Propiedad | Valor que debes usar |
| --- | --- | --- |
| `MYHOME_PUERTO` | `server.port` | Puerto HTTP de My Home. Predeterminado `8080`. Usa otro, como `8081`, si está ocupado. |
| `MYHOME_DIRECCION` | `server.address` | Dirección de escucha. Predeterminada `127.0.0.1`. Si tu despliegue requiere escuchar en todas las interfaces, usa `0.0.0.0`. |
| `MYHOME_ORIGEN_PUBLICO` | `myhome.origen-publico` | Déjalo vacío para el acceso local directo. Con un proxy HTTPS, usa el origen exacto que abre el navegador, como `https://myhome.example.invalid`, sin ruta ni barra final. |
| `MYHOME_HTTPS` | `server.servlet.session.cookie.secure` | Predeterminado `false`. Usa `true` cuando el navegador acceda por HTTPS para que la cookie de sesión se envíe únicamente por HTTPS. |

## APIs Perú para verificar el DNI

`APISPERU_TOKEN` corresponde a `myhome.apisperu.token`. Se requiere al registrar una cuenta, activar una invitación para una persona sin cuenta o crear un administrador mediante mantenimiento. El valor predeterminado está vacío.

1. Crea una cuenta de APIs Perú o inicia sesión en su panel. [Registro](https://www.apisperu.com/admin/register) · [Inicio de sesión](https://www.apisperu.com/admin/login)
2. Activa el servicio **Consultas DNI y RUC** desde tu cuenta y obtén el token del servicio. Consulta la cuota de tu plan en el portal del proveedor. [Consultas DNI y RUC](https://www.apisperu.com/servicios/dniruc)
3. Guarda el token como `APISPERU_TOKEN` en tu entorno o en `myhome.apisperu.token` del archivo privado. Reinicia My Home para aplicarlo.

## Configurar el correo

Si aún estás instalando el proyecto, puedes arrancar con el bloque de correo vacío. Para activar el correo, aplica uno de los ejemplos en `config/application-local.properties` y reinicia My Home. Si prefieres usar variables de entorno, conserva las referencias de la plantilla y define sus valores en la terminal de arranque.

### Enviar por Resend desde tu equipo

En **Domains** de Resend, añade un dominio o subdominio propio y publica los registros DNS indicados hasta que quede verificado. En **API Keys**, crea una clave con permiso **Sending access** para ese dominio y guarda el valor al crearlo. [Verificación del dominio](https://resend.com/docs/dashboard/domains/introduction) · [Panel de claves](https://resend.com/api-keys) · [Permisos de envío](https://resend.com/changelog/new-api-key-permissions)

Completa el bloque de correo de tu archivo privado. Usa tu clave de Resend y una dirección del dominio verificado. Los mensajes nuevos muestran «My Home» como nombre del remitente. Para probar códigos de confirmación o verificación en dos pasos, completa además la [clave Base64](#generar-la-clave-de-los-códigos).

```properties
myhome.resend.api.key=PEGA_TU_CLAVE_DE_RESEND
myhome.resend.remitente=avisos@correo.example.invalid
myhome.correo.url-publica=http://127.0.0.1:8080
myhome.correo.clave-codigos=
myhome.correo.captura-url=
myhome.correo.soporte=
```

La aplicación usa `myhome.correo.url-publica` para construir los enlaces de los avisos. En local, pon el origen que abres en tu navegador. Puedes usar `http://127.0.0.1:8080` o `http://localhost:8080` y ajustar el puerto si lo cambiaste. Los enlaces locales se abren desde el mismo equipo donde corre My Home. Si otras personas necesitan abrirlos, configura el origen HTTPS del despliegue, como `https://myhome.example.invalid`.

### Capturar correos durante las pruebas

Arranca un receptor HTTP local que lea el cuerpo JSON de `POST /emails`, incluido el envío por bloques (`Transfer-Encoding: chunked`). Debe responder con estado 2xx y un JSON como `{"id":"envio-local"}`. Este ejemplo supone que My Home corre en el puerto `8080` y el receptor en el `9011`. Completa la clave Base64 si vas a probar confirmación de buzón o verificación en dos pasos.

```properties
myhome.resend.api.key=
myhome.resend.remitente=avisos@correo.example.invalid
myhome.correo.url-publica=http://127.0.0.1:8080
myhome.correo.clave-codigos=
myhome.correo.captura-url=http://127.0.0.1:9011
myhome.correo.soporte=soporte@example.invalid
```

Con la captura activa, My Home entrega los mensajes al receptor local sin la clave de Resend. Usa cuentas y direcciones ficticias para revisar `html` y `text`. Si un aviso ya tenía intentos al aplicar V21, conserva el formato de texto anterior y su clave de envío. Mantén el origen público y el valor del remitente durante la actualización hasta que terminen esos reintentos.

### Variables de correo

| Variable | Propiedad | Valor que debes usar |
| --- | --- | --- |
| `MYHOME_RESEND_API_KEY` | `myhome.resend.api.key` | Clave privada creada en Resend para el envío real. |
| `MYHOME_RESEND_REMITENTE` | `myhome.resend.remitente` | Dirección de tu dominio verificado. En una captura local puedes usar una dirección ficticia, como `avisos@correo.example.invalid`. |
| `MYHOME_CORREO_URL_PUBLICA` | `myhome.correo.url-publica` | Origen de My Home para los enlaces. Usa HTTPS o HTTP en `127.0.0.1` o `localhost`. Escribe solo esquema, host y puerto si corresponde. |
| `MYHOME_CORREO_CLAVE_CODIGOS` | `myhome.correo.clave-codigos` | Secreto propio de al menos 32 bytes aleatorios en Base64. Se requiere para confirmar el correo y verificar el acceso en dos pasos. Para enviar solo avisos, déjalo vacío. |
| `MYHOME_CORREO_CAPTURA_URL` | `myhome.correo.captura-url` | Origen HTTP del receptor de pruebas en `127.0.0.1`. My Home añade la ruta `/emails`. Para enviar por Resend, déjalo vacío. |
| `MYHOME_CORREO_SOPORTE` | `myhome.correo.soporte` | Dirección de soporte del equipo. Se muestra al solicitar recuperación y se usa en los avisos de veto y de contraseña cambiada. |
| `MYHOME_CORREO_INTERVALOAVISOS` | `myhome.correo.intervalo-avisos` | Frecuencia del procesamiento de avisos. Predeterminado `PT15S` (15 segundos). |
| `MYHOME_BUSQUEDAS_INTERVALO` | `myhome.busquedas.intervalo` | Frecuencia de revisión de coincidencias para grupos de hasta 50 cuentas con alertas activas. Predeterminado `PT1M` (un minuto). |

### Preparar la recuperación para el piloto

Usa `MYHOME_CORREO_URL_PUBLICA` y `MYHOME_ORIGEN_PUBLICO` con el origen HTTPS del despliegue y activa la cookie segura con `MYHOME_HTTPS=true`. Configura el contacto de soporte y desactiva **Click Tracking** para el dominio transaccional de Resend. Verifica el remitente, ambos formatos y los enlaces con un buzón controlado por el equipo. [Seguimiento de enlaces en Resend](https://resend.com/docs/dashboard/domains/tracking)

El enlace lleva el código en un fragmento de la URL. El navegador lo envía en el cuerpo de un formulario para obtener una sesión limitada. Si mantienes registros de acceso en un proxy, guarda el método, la ruta y el estado. Excluye las cadenas de consulta, las cookies y los cuerpos de solicitudes y respuestas del recorrido `/recuperar-contrasena`. Mantén `spring.mvc.log-request-details=false` y evita activar trazas de cuerpos en el transporte de correo o en el proxy.

Si hay un proxy, asegúrate de que Tomcat reciba la IP del cliente desde ese salto de confianza. Restringe el acceso directo a la aplicación y haz que el proxy reemplace las cabeceras de IP que envía el cliente. Por defecto, los límites usan la dirección remota que entrega Tomcat. Si esta corresponde a un proxy sin configurar, todos sus usuarios comparten ese límite. [Configurar Tomcat detrás de un proxy](https://docs.spring.io/spring-boot/4.1/how-to/webserver.html#howto.webserver.use-behind-a-proxy-server)

El trabajador acepta hasta 20 solicitudes por IP y 3 por correo normalizado en 15 minutos. Las solicitudes y los reintentos del enlace se mantienen en memoria de la instancia. Si el proceso se reinicia antes de que llegue el correo, la persona puede solicitar otro enlace. La confirmación de contraseña cambiada continúa en la cola de avisos de PostgreSQL.

### Generar la clave de los códigos

Genera tu clave de códigos una vez y guarda el resultado en tu configuración privada para reutilizarlo en cada arranque. En PowerShell, ejecuta este bloque en una terminal privada. En Linux o macOS, puedes usar `openssl rand -base64 32` si tienes OpenSSL.

```powershell
$generador = [System.Security.Cryptography.RandomNumberGenerator]::Create()
try {
    $bytesClave = New-Object byte[] 32
    $generador.GetBytes($bytesClave)
    [Convert]::ToBase64String($bytesClave)
} finally {
    $generador.Dispose()
}
```

### Resolver errores del correo

| Lo que indica el error | Qué revisar |
| --- | --- |
| `MYHOME_CORREO_URL_PUBLICA` | Copia el origen con el que abres My Home. Por ejemplo, `http://127.0.0.1:8080`. Quita rutas, parámetros y comillas. |
| `MYHOME_CORREO_CAPTURA_URL` | Déjala vacía para usar Resend. Para captura, usa `http://127.0.0.1` con el puerto del receptor. |
| `MYHOME_CORREO_CLAVE_CODIGOS` | Genera el secreto con el comando anterior y pega el Base64 completo, sin comillas. |
| La aplicación arranca y el correo no llega | Revisa el modo elegido, el remitente y el origen de My Home. Para Resend, comprueba el permiso de la clave, el dominio del remitente y el resultado de la solicitud en el panel. [Registros de Resend](https://resend.com/logs) |

## Gemini para la revisión de anuncios

Inicia sesión en Google AI Studio, abre **API Keys** y usa **Create API key** para un proyecto propio. Si tu proyecto de Google Cloud aún no aparece, impórtalo desde **Projects**. Guarda la clave en `MYHOME_GEMINI_API_KEY` o en `myhome.gemini.api.key`. Revisa la cuota y la facturación del proyecto al habilitar el análisis. [Panel de claves de Google AI Studio](https://aistudio.google.com/api-keys) · [Guía de claves de Gemini](https://aistudio.google.com/docs/api-key)

| Variable | Propiedad | Valor que debes usar |
| --- | --- | --- |
| `MYHOME_GEMINI_API_KEY` | `myhome.gemini.api.key` | Clave privada de Google para consultas reales en los modos `asistido` y `automatico`. |
| `MYHOME_GEMINI_MODO` | `myhome.gemini.modo` | `mesa` es el valor inicial, con revisión humana de fotos y cotejo de texto local. `asistido` solicita el análisis de Gemini y la Mesa decide sobre las fotos. `automatico` aplica las decisiones concluyentes sobre fotos y envía los casos ambiguos a la Mesa. |
| `MYHOME_GEMINI_MODELO` | `myhome.gemini.modelo` | Opcional. My Home usa `gemini-3.5-flash-lite` por defecto. [Ficha del modelo](https://aistudio.google.com/docs/models/gemini-3.5-flash-lite) |
| `MYHOME_GEMINI_CAPTURAURL` | `myhome.gemini.captura-url` | Vacío para usar Google. Para pruebas, indica el origen HTTP de un receptor en `127.0.0.1` con puerto explícito, como `http://127.0.0.1:9012`. |
| `MYHOME_GEMINI_INTERVALO` | `myhome.gemini.intervalo` | Frecuencia del procesamiento de fotos y cotejos. Predeterminado `PT5S` (5 segundos). |

Para probar la integración con Google, elige `asistido`, deja vacía la captura y usa fotos y documentos ficticios. Para probar con un receptor local, este debe aceptar `POST /v1beta/interactions` y responder con el formato que espera el cliente. My Home envía las solicitudes de captura sin la clave de Google. [Cliente de Gemini de My Home](../src/main/java/pe/utp/myhome/moderacion/ClienteGemini.java)

## Mapas

Los proveedores predeterminados de mapas funcionan sin una clave de API propia. Puedes usar estas variables o añadir su propiedad al archivo privado.

| Variable | Propiedad | Valor predeterminado y formato |
| --- | --- | --- |
| `MYHOME_MAPAS_GEOCODIFICADORURL` | `myhome.mapas.geocodificador-url` | `https://photon.komoot.io`. Si cambias el proveedor, usa una URL base con API compatible con Photon. |
| `MYHOME_MAPAS_BALDOSASURL` | `myhome.mapas.baldosas-url` | `https://tile.openstreetmap.org/{z}/{x}/{y}.png`. La URL de las imágenes debe usar HTTPS e incluir `{z}`, `{x}` e `{y}`. |

## Mantenimiento y pruebas

Usa las variables de cuentas en la terminal cuando ejecutes el perfil Spring `mantenimiento` con `--spring.main.web-application-type=none`. Introduce la contraseña de forma interactiva, como indica el ejemplo de mantenimiento. [Crear el administrador o restablecer una cuenta](../README.md#crear-el-administrador-o-restablecer-una-cuenta)

| Variable | Cuándo usarla |
| --- | --- |
| `MYHOME_CUENTA_ACCION` | Elige `crear-admin`, `designar-principal`, `recuperar-admin` o `restablecer` (valor predeterminado). |
| `MYHOME_CUENTA_CORREO` | Correo de la cuenta para `crear-admin`, `recuperar-admin` o `restablecer`. |
| `MYHOME_CUENTA_CLAVE` | Nueva contraseña para esas tres acciones. |
| `MYHOME_CUENTA_DNI` | DNI de ocho dígitos para `crear-admin`. Conserva los ceros iniciales y configura también `APISPERU_TOKEN`. |
| `MYHOME_CUENTA_ID` | Identificador interno de una cuenta administrativa activa para `designar-principal`. |

`MYHOME_PRUEBAS_URL` y `MYHOME_LEGADO_URL` son las direcciones JDBC temporales que genera el verificador de PostgreSQL en cada ejecución para las pruebas del esquema vigente y del heredado. [Ejecutar las pruebas de My Home](../README.md#pruebas)
