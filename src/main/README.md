# Aplicación de My Home

Spring Boot inicia el servidor desde [MyHomeApplication.java](java/pe/utp/myhome/MyHomeApplication.java). Spring MVC atiende las solicitudes y Thymeleaf genera las vistas. Consulta el arranque y los requisitos en el [README principal](../../README.md#ejecución-local).

## Código Java

El código de la aplicación está en `java/pe/utp/myhome/`. Los paquetes agrupan controladores, lógica de negocio y acceso a datos según la función.

| Área | Paquetes |
| --- | --- |
| Catálogo, ficha, ubicación y favoritos | [catalogo](java/pe/utp/myhome/catalogo/), [inmuebles](java/pe/utp/myhome/inmuebles/), [ubicaciones](java/pe/utp/myhome/ubicaciones/) y [favoritos](java/pe/utp/myhome/favoritos/) |
| Agenda, alquileres y reseñas | [visitas](java/pe/utp/myhome/visitas/), [alquileres](java/pe/utp/myhome/alquileres/) y [resenas](java/pe/utp/myhome/resenas/) |
| Expedientes y moderación | [archivos](java/pe/utp/myhome/archivos/) y [moderacion](java/pe/utp/myhome/moderacion/) |
| Cuentas, permisos y configuración compartida | [cuenta](java/pe/utp/myhome/cuenta/), [seguridad](java/pe/utp/myhome/seguridad/) y [compartido](java/pe/utp/myhome/compartido/) |
| Chat y avisos | [mensajes](java/pe/utp/myhome/mensajes/), [notificaciones](java/pe/utp/myhome/notificaciones/) y [correo](java/pe/utp/myhome/correo/) |

Flyway ejecuta los scripts de [db/migration](../../db/migration/) y la [migración Java V2](java/db/migration/V2__SanearCredenciales.java). La guía de PostgreSQL describe el orden de aplicación y la actualización de una base heredada. [Base de datos](../../db/README.md)

## Recursos web y configuración

| Ruta | Contenido |
| --- | --- |
| [Plantilla principal](resources/templates/index.html) | Estructura común de la aplicación. |
| [Vistas y fragmentos](resources/templates/) | Pantallas Thymeleaf, componentes reutilizables y plantillas de correo. |
| [Recursos estáticos](resources/static/) | CSS, JavaScript, imágenes y límite geográfico de San Juan de Lurigancho. |
| [Configuración de Spring](resources/application.properties) | Valores predeterminados del servidor y de sus integraciones. El [perfil Supabase](resources/application-supabase.properties) usa el esquema `myhome` y activa la cookie segura. |

Guarda los ajustes propios de cada instalación en variables de entorno o en el archivo local excluido por Git. La guía de configuración explica la conexión, IntiFact, Mailjet, Gemini y el mapa. [Variables de entorno](../../config/README.md)

## Catálogo, visitas y alquileres

El catálogo muestra anuncios aprobados y disponibles de propietarios activos sin veto. La lista y el mapa comparten los filtros. Se puede buscar cerca de ocho estaciones de la Línea 1 de Lima en un radio de 100 a 5 000 metros, calculado desde la ubicación confirmada del anuncio. [Estaciones en OpenStreetMap](https://wiki.openstreetmap.org/wiki/ES:Metro_de_Lima#Estaciones)

La ficha distingue el costo mensual fijo, el desembolso inicial y los importes pendientes de confirmar. Los favoritos permiten comparar hasta tres viviendas y exportar la comparación en PDF con tres seleccionadas. Si un anuncio queda fuera del catálogo, el favorito conserva su título y su estado. Las búsquedas guardadas pueden generar avisos cuando aparece un anuncio que coincide con los filtros. [Pruebas de la comparación](../test/GUIA-DE-PRUEBAS.md#comparar-tres-favoritos-y-descargar-el-pdf)

El propietario puede definir disponibilidad semanal y excepciones por fecha. Las visitas duran 45 minutos y se ofrecen hasta 28 días hacia adelante, en hora de Lima. La reserva comprueba en la misma transacción las agendas del inmueble, el visitante y el propietario. La pausa del anuncio suspende nuevas reservas y conversaciones. Las citas ya registradas conservan su historial.

Desde una visita confirmada, el propietario puede enviar una propuesta a partir de la hora de inicio. Al aceptarla, ambas partes abren el registro de alquiler y pueden adjuntar hasta cinco versiones del contrato firmado. Cada PDF admite hasta 3 MB y 12 páginas, sin contraseña. Al finalizar el alquiler, el anuncio queda en pausa y el registro conserva fechas y archivos.

## Publicaciones y Mesa de Validación

El propietario puede adjuntar un sustento privado en PDF y hasta diez fotos en JPG, PNG o WebP. Cada foto admite hasta 3 MB y 20 megapíxeles, con lados de 240 a 6000 píxeles. Las fotos admitidas aparecen en los anuncios aprobados. Al revisar un reemplazo, la aplicación conserva la portada anterior.

Los anuncios anteriores a V10 requieren confirmar su ubicación para mostrarla en el mapa. Una corrección de ubicación queda dentro de 50 metros del primer punto confirmado y aprobado, y las reservas nuevas se suspenden mientras se revisa. Las visitas futuras conservan su hora cuando se aprueba la nueva ubicación.

La Mesa resuelve los expedientes, registra el motivo de rechazo y puede acreditar una relación de alquiler para habilitar la reseña de la cuenta autorizada. El cotejo de sustento muestra qué campos coinciden, discrepan o requieren revisión humana. Para comprobar un certificado, usa el servicio oficial. [Verificador de SUNARP](https://sprl.sunarp.gob.pe/sprl/verificar-certificado)

El modo `mesa` usa revisión humana para las fotos y cotejo local del texto. Los modos `asistido` y `automatico` habilitan Gemini. El cliente envía miniaturas y fragmentos de texto para su análisis. El cotejo del titular se hace localmente y el PDF original se conserva en My Home. [Configurar Gemini](../../config/README.md#gemini-para-la-revisión-de-anuncios)

## Cuentas y controles del backend

- El registro público permite elegir Inquilino o Propietario. IntiFact verifica el DNI antes del envío del código de correo. El código dura diez minutos y admite cinco intentos. Confírmalo en el mismo navegador. Un reenvío después de un minuto invalida el código anterior y conserva los intentos restantes. [IntiFact](../../config/README.md#intifact-para-verificar-el-dni) · [Correo](../../config/README.md#configurar-el-correo)
- Las cuentas con correo verificado pueden activar los dos pasos. La recuperación de contraseña usa un enlace que vence a los 30 minutos o se invalida cuando se solicita otro. El cambio de contraseña invalida las sesiones anteriores.
- Los formularios de escritura y el cierre de sesión por `POST /logout` requieren CSRF. Las cargas envían el token por cabecera. Un cliente programático puede obtenerlo con `GET /sesion/csrf`, conservar la cookie y solicitarlo de nuevo tras el ingreso. Los servicios verifican el rol y la pertenencia de cada recurso privado.
- La cuenta administradora principal puede invitar a personal de la Mesa, administrar esos permisos y aplicar vetos. Cada invitación vence a las 48 horas y se usa una sola vez. Las acciones sensibles requieren confirmar la contraseña y, si está activo, el segundo paso.

## Crear el administrador o restablecer una cuenta

Ejecuta el [mantenimiento de cuentas](java/pe/utp/myhome/cuenta/MantenimientoCuentas.java) desde la raíz del proyecto con la conexión a la base que corresponda. El perfil Spring `mantenimiento` trabaja sin servidor HTTP. Para `crear-admin`, configura primero IntiFact.

| Acción en `MYHOME_CUENTA_ACCION` | Valores que debes indicar |
| --- | --- |
| `crear-admin` | `MYHOME_CUENTA_CORREO`, `MYHOME_CUENTA_DNI` y `MYHOME_CUENTA_CLAVE`. |
| `restablecer` o `recuperar-admin` | Correo de la cuenta y una contraseña nueva. `recuperar-admin` se aplica a administradores heredados pendientes de recuperación. |
| `designar-principal` | `MYHOME_CUENTA_ID` de una cuenta administradora activa, si la instalación aún carece de principal. |

Para crear el primer administrador desde PowerShell, introduce tus datos en la terminal. La contraseña debe tener al menos ocho caracteres y como máximo 72 bytes en UTF-8.

```powershell
try {
    $env:MYHOME_CUENTA_ACCION = 'crear-admin'
    $env:MYHOME_CUENTA_CORREO = Read-Host 'Correo del administrador'
    $env:MYHOME_CUENTA_DNI = Read-Host 'DNI de ocho dígitos'
    $claveCuenta = Read-Host 'Nueva contraseña' -AsSecureString
    $env:MYHOME_CUENTA_CLAVE = [System.Net.NetworkCredential]::new('', $claveCuenta).Password
    .\mvnw.cmd spring-boot:run '-Dspring-boot.run.arguments=--spring.profiles.active=mantenimiento --spring.main.web-application-type=none'
} finally {
    Remove-Item Env:MYHOME_CUENTA_ACCION, Env:MYHOME_CUENTA_CORREO,
                Env:MYHOME_CUENTA_DNI, Env:MYHOME_CUENTA_CLAVE -ErrorAction SilentlyContinue
    $claveCuenta = $null
}
```

Si aún falta el administrador principal, consulta `id_usuario` en `usuarios` para identificar la cuenta activa con rol `ADMIN`. Configura `MYHOME_CUENTA_ACCION=designar-principal` y `MYHOME_CUENTA_ID`, y repite el comando de Maven. Puedes comprobar el resultado en `usuarios.administrador_principal`. Consulta la guía de pruebas para ver el ejemplo de `restablecer` en PowerShell y Bash. [Asignar una contraseña de ensayo](../test/GUIA-DE-PRUEBAS.md#asignar-una-contraseña-propia-a-una-cuenta-de-ensayo)

### Usar el mantenimiento con Supabase

Aplica primero las migraciones. Usa el perfil `supabase,mantenimiento` en los argumentos de Spring. Configura `MYHOME_DB_HOST` y `MYHOME_DB_PROYECTO` con los datos de **Connect → Session pooler**, `MYHOME_DB_PUERTO=5432`, `MYHOME_DB_CERTIFICADO` con la ruta del certificado CA y `MYHOME_DB_CLAVE` con la contraseña del rol `myhome_aplicacion`. La aplicación valida el servidor con TLS y consulta las cuentas en `myhome.usuarios`. [Conectar a PostgreSQL en Supabase](https://supabase.com/docs/guides/database/connecting-to-postgres)

Desde el SQL Editor de tu proyecto puedes identificar la cuenta que acabas de crear y comprobar si ya figura como principal.

```sql
BEGIN;
SET LOCAL ROLE myhome_migraciones;
SELECT id_usuario, correo, administrador_principal
FROM myhome.usuarios
WHERE rol = 'ADMIN';
COMMIT;
```
