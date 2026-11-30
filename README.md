# My Home

Plataforma de búsqueda de vivienda, publicaciones, visitas y reseñas para San Juan de Lurigancho. Backend Java 21, Spring Boot 4.1.3, Spring MVC, Thymeleaf, Spring Data JPA y PostgreSQL 18.

## Arranque local

1. Instala JDK 21 y PostgreSQL 18. En Windows, `mvnw.cmd` selecciona JDK 21. Si está en una carpeta personalizada, indica esa carpeta en `JAVA_HOME`. En Linux y macOS, configura `JAVA_HOME` antes de ejecutar el wrapper.
2. Crea y configura tu base local según [la guía de PostgreSQL de My Home](db/README.md#crear-una-instalación-nueva). Para una base con tablas y sin historial de Flyway, sigue [el procedimiento heredado](db/README.md#actualizar-una-base-heredada).
3. Abre la carpeta raíz del proyecto en VS Code y usa su terminal integrada. Ejecuta el comando de tu sistema con la base local de desarrollo configurada.

| Sistema | Comando |
| --- | --- |
| Windows (PowerShell) | `.\mvnw.cmd -Pdesarrollo clean spring-boot:run` |
| Linux o macOS | `sh ./mvnw -Pdesarrollo clean spring-boot:run` |

El perfil `desarrollo` limpia `target/desarrollo`, recompila el código y los recursos actuales y aplica las migraciones pendientes de Flyway antes de validar el esquema. La cuenta de PostgreSQL configurada debe poder modificar el esquema de desarrollo. Los demás archivos de `target` quedan fuera de esta limpieza.

Abre [My Home local](http://127.0.0.1:8080) cuando Spring confirme el arranque. Después de cambiar código, plantillas o migraciones, detén la ejecución con `Ctrl+C` y repite el mismo comando. El wrapper descarga y verifica Maven 3.9.16 en la primera ejecución. Maven necesita conexión al obtener dependencias que aún falten en el equipo. En Linux y macOS, instala `unzip` para extraer la distribución.

Para recorrer el sistema con cuentas y escenarios ficticios, consulta [la carga opcional de datos de prueba](db/DATOS-PRUEBA.md).

## Organización

| Ruta | Contenido |
| --- | --- |
| [config/](config/) | Guía de variables de entorno y plantilla para cada equipo. |
| [db/](db/) | Esquema vigente, copia histórica del SQL original y guía de instalación. |
| [scripts/](scripts/) | Verificación con un PostgreSQL temporal. |
| [src/main/java/pe/utp/myhome/](src/main/java/pe/utp/myhome/) | Backend por función, con catálogo, cuentas, inmuebles, visitas, reseñas, seguridad y utilidades compartidas. |
| [src/main/resources/templates/](src/main/resources/templates/) | Plantilla principal y fragmentos de cada vista. |
| [src/main/resources/static/](src/main/resources/static/) | Estilos y JavaScript de My Home. |
| [src/test/](src/test/) | Pruebas de backend y migraciones. |

La plataforma usa Spring Boot 4.1.3, Spring MVC, Thymeleaf, Spring Data JPA y Flyway 12.4.0. El servidor integrado usa Tomcat 11.0.29 con las correcciones de seguridad de esa versión. [Avisos de seguridad de Tomcat 11](https://tomcat.apache.org/security-11.html)

## Configurar la conexión

Copia [el ejemplo](config/application-local.example.properties) a `config/application-local.properties` y guarda el archivo en UTF-8. Puedes reemplazar las referencias por tus valores locales o definir las variables de entorno de la tabla. Git excluye el archivo privado. Si ya tienes `application-local.properties` en la raíz, My Home también lo lee. Cuando están presentes ambos archivos, el de `config/` tiene prioridad.

| Variable | Uso |
| --- | --- |
| `MYHOME_DB_URL` | URL JDBC de la base My Home. |
| `MYHOME_DB_USUARIO` | Cuenta PostgreSQL; valor predeterminado `myhome_app`. |
| `MYHOME_DB_CLAVE` | Contraseña local, sin valor predeterminado. |
| `MYHOME_PUERTO` | Puerto HTTP; predeterminado 8080. |
| `MYHOME_DIRECCION` | Dirección de escucha; predeterminada 127.0.0.1. |
| `MYHOME_HTTPS` | `true` para enviar la cookie de sesión exclusivamente por HTTPS. El perfil `supabase` activa esta protección. |
| `INTIFACT_API_KEY` | Clave privada de API Consultas de IntiFact para verificar el DNI en las altas de cuentas. |

Los argumentos de arranque tienen prioridad sobre el archivo local y la configuración predeterminada. Para operar, usar una cuenta con permisos limitados; la aplicación no necesita ser superusuario. La cuenta utilizada al migrar sí requiere permisos para crear y modificar los objetos de su esquema.

La aplicación escucha en `127.0.0.1` de forma predeterminada. Si cambias el puerto o la dirección, consulta el puerto que muestra Spring en el arranque.

## Verificar el DNI al crear una cuenta

Copia tu clave de API Consultas de IntiFact a la variable de entorno `INTIFACT_API_KEY` o a la propiedad `myhome.intifact.api-key` en `config/application-local.properties`. Reinicia My Home para cargar el valor. El archivo local está excluido de Git. [Documentación de API Consultas](https://docs.intifact.com/docs/consultas)

El registro público, la activación por invitación y `crear-admin` comprueban el formato y los duplicados antes de consultar el DNI. En el registro público, My Home verifica el DNI antes de enviar el código de confirmación al correo. My Home guarda el nombre devuelto por IntiFact después de comprobar que el número coincida, que la respuesta contenga nombres y al menos un apellido, y que los campos sean coherentes. El servidor rechaza expresiones institucionales conocidas. El perfil muestra el nombre como dato de solo lectura. [Documentación de la consulta DNI](https://docs.intifact.com/docs/consultas/dni)

El correo y la contraseña sirven para iniciar sesión. El registro público también pide elegir entre inquilino y propietario.

## Correo, acceso y avisos

Al registrarte o activar una invitación, confirma el código de seis dígitos en el mismo navegador para crear la cuenta. El código dura hasta diez minutos y admite cinco intentos. Puedes reenviarlo después de un minuto. Cada reenvío invalida el código anterior y mantiene los intentos restantes. Si la sesión de registro vence, abre el formulario de nuevo.

En **Mi cuenta → Seguridad**, las cuentas anteriores pueden confirmar su buzón y cualquier cuenta con correo verificado puede activar **Verificación en dos pasos por correo**. Si cambias el correo con los dos pasos activos, se verifica primero la dirección anterior y después la nueva.

Desde el inicio de sesión, abre **¿Olvidaste tu contraseña?** para recuperar una cuenta activa con correo verificado y sin veto vigente. El enlace dura 30 minutos o hasta que solicites otro. Al guardar la nueva contraseña, se invalidan las sesiones anteriores y el próximo ingreso vuelve a pedir el segundo paso si está habilitado. Si perdiste acceso al buzón, utiliza el contacto de soporte que configure el equipo de My Home.

En **Mi cuenta → Avisos por correo**, elige visitas, anuncios o alquileres. Estos avisos incluyen un enlace privado al detalle. Las acciones de administración de cuentas piden un código adicional cuando el administrador principal tiene activados los dos pasos.

My Home prepara los correos en HTML y texto plano. El envío utiliza la API HTTPS de Mailjet y ambos formatos se pueden probar con un receptor local. Para que otras personas abran los enlaces, usa el origen HTTPS de tu despliegue. [Configurar el correo](config/README.md#configurar-el-correo)

## Crear el administrador o restablecer una cuenta

Desde la cuenta principal, usa **Administradores → Invitar administrador** para dar acceso operativo a la Mesa de Validación.
Confirma con tu contraseña actual al generar o revocar un enlace. Compártelo con la persona indicada,
que completará el DNI, elegirá su contraseña y confirmará el código enviado al correo de la invitación. El enlace es de un solo uso y vence a las 48 horas.
El código está después de `#token=` en el enlace. Al abrirlo, el navegador envía el código en un formulario y limpia la barra de direcciones.
Una nueva invitación al mismo correo invalida la anterior.

Las cuentas están en PostgreSQL y no dependen del usuario de Windows que las creó. El archivo cifrado
de recuperación local es una ayuda para recuperar credenciales; no es necesario para que el cliente
ingrese con su cuenta. Desde **Mi cuenta y configuración** se puede actualizar el teléfono, elegir
el tema y cambiar la contraseña verificando la actual. El teléfono es opcional y admite nueve dígitos;
se propone al agendar nuevas visitas sin modificar los datos de las anteriores.
Después del cambio, las sesiones anteriores dejan de tener acceso.

La herramienta de mantenimiento se conserva para crear el primer administrador de una instalación
nueva o recuperar una cuenta. Se ejecuta en el servidor o equipo de esa instalación, sin servidor
HTTP y con acceso a su configuración de base de datos. No hay registro administrativo libre.

Ejemplo PowerShell para crear el primer administrador; introducir valores propios en las preguntas:

```powershell
$env:MYHOME_CUENTA_ACCION = 'crear-admin'
$env:MYHOME_CUENTA_CORREO = Read-Host 'Correo del administrador'
$env:MYHOME_CUENTA_DNI = Read-Host 'DNI de ocho digitos'
$claveCuenta = Read-Host 'Nueva contraseña' -AsSecureString
$env:MYHOME_CUENTA_CLAVE = [System.Net.NetworkCredential]::new('', $claveCuenta).Password
try {
    .\mvnw.cmd spring-boot:run '-Dspring-boot.run.arguments=--spring.profiles.active=mantenimiento --spring.main.web-application-type=none'
} finally {
    Remove-Item Env:MYHOME_CUENTA_CLAVE
    $claveCuenta = $null
}
```

V15 designa como principal a la cuenta administrativa existente de `admin@demo.myhome.invalid`. La designación queda asociada a su identificador interno y se conserva si la cuenta cambia de correo. Si la instalación aún carece de principal, obtén el `id_usuario` de la cuenta administrativa activa que corresponda y ejecuta el mantenimiento una vez.

```powershell
$env:MYHOME_CUENTA_ACCION = 'designar-principal'
$env:MYHOME_CUENTA_ID = Read-Host 'ID interno del administrador activo'
try {
    .\mvnw.cmd spring-boot:run '-Dspring-boot.run.arguments=--spring.profiles.active=mantenimiento --spring.main.web-application-type=none'
} finally {
    Remove-Item Env:MYHOME_CUENTA_ID, Env:MYHOME_CUENTA_ACCION
}
```

Para una cuenta existente, usa `MYHOME_CUENTA_ACCION=restablecer`, su correo y una nueva contraseña. La herramienta conserva su rol, actualiza el hash y activa la cuenta. Introduce la contraseña con el campo seguro del ejemplo.

Las claves nuevas necesitan al menos ocho caracteres y hasta 72 bytes UTF-8. Se utiliza bcrypt con coste 12 y sal aleatoria. Las cuentas públicas solo pueden registrarse como inquilino o propietario. El rol REPRESENTANTE conserva sus datos existentes, pero su recorrido específico sigue pendiente de definición.

### Crear el administrador principal en Supabase desde Windows

En Supabase, My Home guarda sus cuentas en `myhome.usuarios` y verifica las contraseñas con Spring Security. Una vez aplicado Flyway, ejecuta el perfil `supabase,mantenimiento` en tu equipo para que My Home valide el DNI con IntiFact, genere el hash bcrypt e inserte la cuenta en Supabase. Guarda la contraseña web en tu gestor local.

Para consultar el ID entre las dos operaciones, ejecuta este bloque en el **SQL Editor** del proyecto de Supabase. Busca la fila con el correo que acabas de indicar. Si la cuenta ya existe con rol `ADMIN`, usa su ID para ejecutar solo `designar-principal` con la misma conexión.

```sql
BEGIN;
SET LOCAL ROLE myhome_migraciones;
SELECT id_usuario, correo, administrador_principal
FROM myhome.usuarios
WHERE rol = 'ADMIN';
COMMIT;
```

Ejecuta el siguiente bloque en una terminal PowerShell nueva, en la raíz del proyecto. Usa el host y la referencia que aparecen en **Connect → Session pooler**, el certificado CA descargado de Supabase y la contraseña del rol PostgreSQL `myhome_aplicacion`. La conexión valida el servidor con TLS. [Conectar a PostgreSQL en Supabase](https://supabase.com/docs/guides/database/connecting-to-postgres)

```powershell
$argumentosMantenimiento = '-Dspring-boot.run.arguments=--spring.profiles.active=supabase,mantenimiento --spring.main.web-application-type=none'
try {
    $env:MYHOME_DB_HOST = Read-Host 'Host del Session pooler'
    $env:MYHOME_DB_PROYECTO = Read-Host 'Referencia del proyecto'
    $env:MYHOME_DB_PUERTO = '5432'
    $env:MYHOME_DB_CERTIFICADO = Read-Host 'Ruta local del certificado CA de Supabase'
    $claveBase = Read-Host 'Contraseña del rol myhome_aplicacion' -AsSecureString
    $claveDni = Read-Host 'Clave de API Consultas de IntiFact' -AsSecureString
    $env:MYHOME_DB_CLAVE = [System.Net.NetworkCredential]::new('', $claveBase).Password
    $env:INTIFACT_API_KEY = [System.Net.NetworkCredential]::new('', $claveDni).Password

    $env:MYHOME_CUENTA_ACCION = 'crear-admin'
    $env:MYHOME_CUENTA_CORREO = Read-Host 'Correo real del administrador'
    $env:MYHOME_CUENTA_DNI = Read-Host 'DNI de ocho dígitos'
    $claveCuenta = Read-Host 'Contraseña web guardada en tu gestor' -AsSecureString
    $env:MYHOME_CUENTA_CLAVE = [System.Net.NetworkCredential]::new('', $claveCuenta).Password
    .\mvnw.cmd spring-boot:run $argumentosMantenimiento
    if ($LASTEXITCODE -ne 0) { throw 'Revisa la salida del alta antes de continuar.' }
    Remove-Item Env:MYHOME_CUENTA_CLAVE, Env:MYHOME_CUENTA_DNI, Env:MYHOME_CUENTA_CORREO, Env:INTIFACT_API_KEY

    $env:MYHOME_CUENTA_ACCION = 'designar-principal'
    $env:MYHOME_CUENTA_ID = Read-Host 'Consulta el id_usuario en el SQL Editor e introdúcelo aquí'
    .\mvnw.cmd spring-boot:run $argumentosMantenimiento
    if ($LASTEXITCODE -ne 0) { throw 'Revisa la salida de la designación.' }
} finally {
    Remove-Item Env:MYHOME_DB_HOST, Env:MYHOME_DB_PROYECTO, Env:MYHOME_DB_PUERTO,
                Env:MYHOME_DB_CERTIFICADO, Env:MYHOME_DB_CLAVE, Env:INTIFACT_API_KEY,
                Env:MYHOME_CUENTA_ACCION, Env:MYHOME_CUENTA_CORREO, Env:MYHOME_CUENTA_DNI,
                Env:MYHOME_CUENTA_CLAVE, Env:MYHOME_CUENTA_ID -ErrorAction SilentlyContinue
    $claveBase = $tokenDni = $claveCuenta = $null
}
```

Vuelve a consultar la cuenta y comprueba que `administrador_principal = true`. My Home admite un único administrador principal. Desde **Administradores**, esa cuenta puede invitar a administradores operativos. Cada persona invitada elige su propia contraseña al activar el enlace.

## Resolver problemas de arranque

- En la terminal de PowerShell de VS Code, comprueba el Java que utiliza My Home con `.\mvnw.cmd -v`. La salida debe indicar Java 21. El wrapper selecciona Java para Maven y los procesos que este inicia.
- Si Windows PowerShell 5.1 abre otra carpeta al iniciar en una ruta con corchetes, entra al proyecto con `Set-Location -LiteralPath 'C:\ruta\My Home [equipo]'`, usando tu ruta.
- Si falla la conexión, comprueba que PostgreSQL esté en ejecución y que la URL JDBC del archivo privado apunte a tu base. El ejemplo usa `jdbc:postgresql://127.0.0.1:5432/myhome_sjl`.
- Si PostgreSQL rechaza la clave, revisa la cuenta y la contraseña del rol PostgreSQL configurado. El inicio de sesión web utiliza su propia cuenta de My Home.
- Si el puerto HTTP está ocupado, detén la ejecución anterior de My Home con `Ctrl+C` en su terminal. Si lo usa otro programa, elige otro puerto con `MYHOME_PUERTO` o cambia `server.port` en tu configuración privada.
- Si Maven no puede limpiar `target/desarrollo` en una carpeta sincronizada por OneDrive, abre el proyecto desde una carpeta local sin sincronización.
- Si Flyway informa que el historial o las tablas ya no coinciden, confirma la base en tu URL JDBC y consulta [la guía de la base de datos](db/README.md).

## Controles del backend

Las escrituras utilizan objetos de entrada específicos. Identificadores de cuenta, propietario, sello y promedio no son campos editables desde el registro o la publicación. La identidad de inquilinos y autores se obtiene de la cuenta autenticada. Los paneles y acciones privadas se limitan por identificadores persistentes.

En **Agenda de visitas → Configurar disponibilidad por inmueble**, el propietario puede definir franjas semanales y cerrar una fecha o darle un horario especial. El horario predeterminado ofrece turnos los sábados a las 10:30 y 15:30, y los domingos a las 11:00 y 16:00. Los cambios se aplican a nuevas reservas.

El visitante elige un día y una hora en Lima entre los turnos de 45 minutos que empiezan dentro de los próximos 28 días. Confirma la fecha y la hora en el mismo modal. En cada reserva se comprueban en una transacción las agendas del inmueble, del visitante y de su propietario. Un reenvío del mismo usuario devuelve la cita que ya confirmó. En **Mis visitas**, abre **Ver costos y datos del anuncio** para consultar el propietario, los costos y los servicios cuando su ficha está disponible.

Desde la hora de inicio de una visita confirmada con fecha registrada, el propietario puede enviar al visitante una propuesta. En **Mi panel**, el inquilino puede abrir sus próximas visitas, revisar las propuestas pendientes y consultar el registro de sus alquileres en curso. La sección **Propuestas y alquileres** de **Mis visitas** conserva el historial.

El historial conserva las citas canceladas y los horarios heredados sin fecha. Si la administración rechaza un inmueble, las citas futuras pasan al historial con el motivo de cancelación. La cancelación conserva quién la realizó y cuándo.

Las solicitudes de escritura requieren un token CSRF de la sesión. Los formularios envían sus datos en el cuerpo. En las cargas de archivos, el navegador envía el token por cabecera antes de que el servidor procese el contenido. Los clientes programáticos obtienen el token con `GET /sesion/csrf`, conservan la cookie y envían la cabecera indicada. Vuelve a solicitar el token después del inicio de sesión. [Protección CSRF de Spring Security](https://docs.spring.io/spring-security/reference/7.1/servlet/exploits/csrf.html)

Cerrar sesión requiere `POST /logout` y el token vigente. La vista de mensajes usa un POST protegido para marcar como leídos los mensajes que muestra. El navegador recibe la actualización en JSON y muestra el contenido como texto. El ingreso admite hasta diez intentos por minuto por IP y por correo normalizado en cada instancia.

Los avisos de éxito y error se generan en el servidor. La política de contenido permite scripts y hojas de estilo propios, y limita las imágenes externas al proveedor de mapas configurado. [Content Security Policy](https://www.w3.org/TR/CSP3/)

## Catálogo

La lista, el mapa y las fichas muestran anuncios aprobados y disponibles de propietarios activos sin veto vigente. Los filtros de modalidad y tipo de vivienda se pueden combinar. El precio máximo de la búsqueda se aplica a la renta mensual.

El costo mensual fijo suma renta, mantenimiento y servicios cobrados como cargo fijo mensual. Los consumos se pagan aparte. El desembolso inicial suma garantía y adelanto. Los importes parciales indican cuánto está declarado y qué total sigue por confirmar. La fecha de mudanza se informa en la ficha y el calendario conserva sus propios horarios de visita.

Desde **Mis publicaciones → Editar ficha** se pueden completar los datos de anuncios anteriores. Los cambios de tipo, área o cantidad de habitaciones pasan por la Mesa. Para departamentos y casas, el formulario acepta desde 20 m². Para estudios acepta desde 12 m² y para cuartos desde 5 m². Al publicar un cuarto, el propietario declara cómo se usa el baño y qué espacios se comparten.

Desde la tarjeta o la ficha puedes guardar un anuncio y verlo en **Panel → Favoritos**. Si el anuncio sale del catálogo, se conserva el título conocido y se muestra su estado. La opción de quitarlo sigue disponible.

Desde **Favoritos → Comparar anuncios**, selecciona hasta tres viviendas. La tabla comparte los cálculos de la ficha y muestra cuándo falta confirmar un dato. Si una vivienda seleccionada sale del catálogo, la tabla conserva el título guardado y oculta los detalles del anuncio.

Desde **Buscar → Guardar esta búsqueda**, ponle un nombre a los filtros aplicados. En **Mis búsquedas guardadas** puedes consultar los mismos resultados, editar los filtros y activar o desactivar alertas. El proceso revisa las ofertas públicas y agrupa las coincidencias en un aviso por anuncio y cuenta. Para recibir avisos nuevos por correo, confirma tu dirección y activa **Búsquedas guardadas** en **Mi cuenta → Avisos por correo**. Antes de cada intento de entrega se comprueban la publicación, los filtros activos y las preferencias de la cuenta.

En **Filtros → Cerca del metro**, elige una estación de la Línea 1 y un radio de 100 a 5 000 metros. Se muestran las mismas viviendas en la lista y el mapa, con la distancia en línea recta entre el punto confirmado del anuncio y el de la estación.

My Home usa ocho nodos de estación de OpenStreetMap en WGS84. Los puntos corresponden a Bayóvar (5302585870), Santa Rosa (5307198412), San Martín (2833979885), San Carlos (2833979844), Los Postes (5302565074), Los Jardines (5047084994), Pirámide del Sol (5302565067) y Caja de Agua (5302564903). Se contrastaron los nombres y el orden con la guía de Ositrán. [Nodos y recorrido de OpenStreetMap](https://wiki.openstreetmap.org/wiki/ES:Metro_de_Lima#Estaciones) · [Guía de Ositrán](https://www.ositran.gob.pe/anterior/wp-content/uploads/2024/09/guia-usuarios-linea-1.pdf)

El propietario puede pausar, confirmar o reactivar un anuncio desde el panel o desde **Mis publicaciones**. La pausa suspende las reservas y conversaciones nuevas. Las citas, conversaciones y propuestas existentes se conservan. Una propuesta emitida se puede aceptar mientras el anuncio siga aprobado y el titular, la cuenta visitante y la cita cumplan las condiciones del alquiler. El panel pide confirmar tras 30 días y el historial registra las confirmaciones del propietario. El aviso de vigencia es informativo.

El mapa y las fichas muestran el punto confirmado por el propietario cuando el anuncio es público. Los marcadores se agrupan por cercanía y nivel de zoom y sus enlaces conservan los filtros. Los anuncios anteriores a V10 mantienen sus coordenadas históricas, pero aparecen como «Ubicación por confirmar» hasta que su propietario las sustituya o confirme expresamente. No se les asigna un punto por zona.

Al publicar o corregir un anuncio, el propietario busca una referencia o selecciona el punto con clic, arrastre, teclado o coordenadas manuales. El servidor comprueba el límite de San Juan de Lurigancho. Las correcciones de dirección y marcador quedan dentro de 50 metros del primer punto confirmado y aprobado. La Mesa revisa la corrección con las reservas nuevas suspendidas. Al aprobarla, las citas futuras conservan su hora, reciben la dirección aprobada y generan un aviso para los visitantes. Resuelve las propuestas de alquiler vigentes antes de cambiar la ubicación.

La proyección pública omite coordenadas sin confirmar o pendientes de revisión y los datos privados del anuncio. El navegador presenta títulos y zonas como texto. Los códigos de sustento y contrato se usan en la revisión correspondiente y se omiten del catálogo público.

Al publicar, corregir o gestionar un anuncio, el propietario puede adjuntar un PDF privado y hasta diez fotografías propias. Desde **Gestionar archivos** elige la portada, retira fotos y consulta el motivo de los rechazos. Las fotos admitidas se incorporan a la galería de los anuncios aprobados. Mientras se analiza un reemplazo, se muestra la portada anterior. Un rechazo conserva esa portada y elimina el archivo y la miniatura rechazados. Guardar otra selección sustituye las fotos de la edición anterior que sigan pendientes.

Puedes subir fotos JPG, PNG o WebP de hasta 3 MB cada una. Cada lado debe medir entre 240 y 6000 píxeles, con un máximo de 20 megapíxeles por foto.

Desde el expediente, la Mesa puede resolver las fotos por revisar, descargar el PDF privado y consultar el cotejo de partida, titular, dirección, superficie y marcador. Cada campo indica si coincide, discrepa o quedó inconcluso y muestra la página cuando se pudo identificar. Los escaneos sin texto seleccionable quedan para revisión humana. Para comprobar la autenticidad del certificado utiliza el servicio oficial. [Verificador de SUNARP](https://sprl.sunarp.gob.pe/sprl/verificar-certificado)

### Configurar la revisión con Gemini

Define la clave en el archivo local con `myhome.gemini.api.key` o con `MYHOME_GEMINI_API_KEY` si usas el ejemplo de configuración. El modelo predeterminado es `gemini-3.5-flash-lite`. El proceso asíncrono envía miniaturas JPEG recodificadas y fragmentos de texto de la partida. La comparación del titular ocurre localmente. El PDF original se conserva en My Home. [Modelo Gemini](https://aistudio.google.com/docs/models/gemini-3.5-flash-lite) · [Interactions API](https://aistudio.google.com/docs/interactions-overview)

| `myhome.gemini.modo` | Comportamiento |
| --- | --- |
| `mesa` | Modo inicial. Las fotos llegan a revisión humana y el cotejo de texto se ejecuta localmente. |
| `asistido` | Gemini clasifica las fotos y ayuda a identificar los campos documentales. La Mesa decide qué fotos admitir o rechazar. |
| `automatico` | Las clasificaciones concluyentes admiten o rechazan la foto. Los casos ambiguos y errores pasan a la Mesa. |

Para probar la API de Google con una base y archivos ficticios, configura `myhome.gemini.modo=asistido` y deja `myhome.gemini.captura-url=` vacío. Una clave escrita directamente en `myhome.gemini.api.key` basta. Reinicia la aplicación desde la raíz del repositorio para cargar los cambios.

Para ensayar el contrato HTTP, `myhome.gemini.captura-url` permite indicar un servidor en `127.0.0.1` que reciba `POST /v1beta/interactions`. Al definirla, My Home dirige las solicitudes a la captura local y omite la clave de Google. Antes de procesar datos reales, comprueba la facturación activa y las condiciones de tratamiento. Usa el modo asistido para comparar las clasificaciones con decisiones humanas y medir falsos rechazos y omisiones antes de activar el modo automático. [Condiciones de Gemini API](https://aistudio.google.com/docs/terms)

## Registro del alquiler

Desde **Agenda de visitas**, el propietario propone la renta y la garantía de la publicación junto con la fecha de inicio, la fecha de término y las condiciones del alquiler. El inquilino revisa la propuesta en **Mis visitas**. Al aceptarla, ambas cuentas pueden abrir **Ver registro del alquiler**. Las propuestas aceptadas antes de V27 conservan el historial y muestran las fechas como pendientes. El propietario puede registrar las fechas ya acordadas y el sistema guarda cuándo lo hizo.

Las dos cuentas vinculadas pueden adjuntar hasta cinco versiones del contrato firmado y descargar sus archivos con nombre, autor y fecha de carga. Cada PDF admite hasta 3 MB y 12 páginas, sin contraseña. El sistema no crea otra versión si recibe el mismo archivo.

Cuando termine el acuerdo, el propietario debe seleccionar **Finalizar alquiler** en el registro. El anuncio queda en pausa. Desde **Mis publicaciones** puede reactivarlo si conserva la aprobación y su cuenta está habilitada. Los cambios de ficha, ubicación o sustento que requieren validación pasan por el mismo proceso de revisión de la Mesa. El historial conserva el cierre, la primera reapertura y los PDF de cada alquiler.

## Operaciones administrativas

En la Mesa de validación, revisa el sustento y usa **Aprobar anuncio** para habilitar las visitas. El rechazo pide un motivo de 3 a 500 caracteres. La Mesa y el panel del propietario muestran el motivo mientras el anuncio está rechazado. Las visitas futuras canceladas quedan en el historial.

**Anuncios** muestra primero los pendientes y permite filtrar por estado o buscar por título, zona y
propietario. **Contratos y reseñas** conserva la acreditación y moderación en una sección separada.
El formulario del contrato se abre al solicitar esa acción. **Administradores** reúne las cuentas
del equipo y sus invitaciones para la cuenta principal. En **Cuentas y vetos**, el principal puede conceder acceso operativo, desinvitar, aplicar un veto con vencimiento en hora de Lima y levantarlo. Para cada decisión debe confirmar su contraseña y, si tiene activados los dos pasos, el código enviado a su buzón.

Desinvitar devuelve el rol anterior o asigna Inquilino a las cuentas creadas como administradoras. Un veto cierra las sesiones, oculta los anuncios, cancela las visitas futuras y retira las propuestas pendientes. La persona afectada recibe el motivo y el vencimiento al comprobar sus credenciales y también por correo cuando el buzón está verificado. Las contrapartes reciben avisos de las visitas y propuestas afectadas. Al vencer o levantar el veto se vuelve a evaluar el acceso y la publicación. Los alquileres confirmados permanecen en el historial.

La Mesa de Validación permite acreditar un contrato indicando el inmueble verificado, el correo de la cuenta arrendataria, el código y el sustento. El botón de calificación aparece en el catálogo de la cuenta acreditada cuando tiene un contrato disponible para reseñar.

Los siguientes endpoints también aceptan POST de formulario con sesión ADMIN y protección CSRF.

| Ruta | Parámetros | Resultado |
| --- | --- | --- |
| `/admin/inmuebles/asignar` | `idInmueble`, `idPropietario` | Concilia un inmueble heredado sin titular; vuelve a pendiente y exige nueva revisión. |
| `/admin/resenas/acreditar` | `idInmueble`, `idInquilino`, `codigoContrato`, `observacion` | Registra quién acreditó manualmente una relación de arrendamiento y su sustento. |

La acreditación exige que la administración haya comprobado la relación por fuera del sistema; no consulta automáticamente SUNARP ni valida un archivo. El código de contrato introducido por un usuario no acredita nada por sí solo. Después de acreditarse, la persona autorizada puede publicar una opinión con sus seis notas entre uno y cinco. La moderación conserva la opinión fuera de publicación y recalcula el promedio.

## Pruebas

Para ejecutar las pruebas aisladas con H2, usa `.\mvnw.cmd test` en Windows o `sh ./mvnw test` en Linux o macOS. Los casos de migración y arranque de PostgreSQL se ejecutan con el verificador temporal.

El verificador requiere Python 3, JDK 21 y los binarios de PostgreSQL 18. En Windows usa la misma detección de JDK que `mvnw.cmd`. Si los binarios de PostgreSQL están en el `PATH`, ejecuta `python scripts/pruebas_postgresql.py`. También puedes indicar la carpeta de PostgreSQL de tu instalación.

```powershell
python scripts/pruebas_postgresql.py --binarios 'C:\Program Files\PostgreSQL\18\bin'
```

En Linux o macOS, usa `python3` y, si los binarios están fuera del `PATH`, añade `--binarios` con la carpeta que devuelve `pg_config --bindir`. También puedes seleccionar el JDK con `--jdk`. Ejecuta el verificador con tu usuario local.

El script inicia su propio clúster en un puerto temporal de `127.0.0.1`, ejecuta la suite completa y lo detiene al salir. Compila en una carpeta exclusiva de esa ejecución para evitar interferencias de la compilación automática del IDE. Guarda el informe y los logs bajo `target/postgresql-pruebas-*`. La autenticación `trust` pertenece al clúster de pruebas.
