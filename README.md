# My Home

Aplicación web para buscar y publicar viviendas en alquiler en San Juan de Lurigancho. Ofrece espacios para inquilinos, propietarios y la Mesa de Validación.

> **Integridad académica.** My Home es un repositorio académico y de portafolio. Si eres estudiante, copiar este proyecto, total o parcialmente, y presentarlo como propio puede infringir el código de conducta de tu institución. El autor no se hace responsable de las sanciones que puedan derivarse de esa conducta.

## Funciones

- Búsqueda de viviendas por filtros y en el mapa, favoritos, comparaciones en PDF y alertas de búsquedas guardadas.
- Publicación de viviendas con fotos y sustento privado, revisión de anuncios y gestión de su vigencia.
- Agenda de visitas, chat entre las partes, propuestas de alquiler, contratos privados y reseñas verificadas.
- Registro con verificación de DNI y correo, recuperación de contraseña y verificación en dos pasos por correo.

## Tecnologías

Java 21, Spring Boot, Spring MVC, Thymeleaf, PostgreSQL, Flyway, Bootstrap y Leaflet. Una sola aplicación sirve las vistas y procesa las solicitudes.

## Ejecución local

Necesitas JDK 21 y PostgreSQL 18. Maven Wrapper gestiona Maven. En Linux y macOS, usa `unzip` y configura `JAVA_HOME` si Java 21 no se selecciona por defecto.

1. Crea la base y el rol de desarrollo. Si ya tienes una instalación, revisa primero su procedimiento de actualización. [Guía de PostgreSQL](db/README.md)
2. Copia la [plantilla de configuración](config/application-local.example.properties) a `config/application-local.properties` y completa la conexión. Git ignora el archivo local. [Variables de entorno](config/README.md)
3. Ejecuta el comando de tu sistema desde la raíz del repositorio.

| Sistema | Comando |
| --- | --- |
| Windows PowerShell | `.\mvnw.cmd -Pdesarrollo clean spring-boot:run` |
| Linux o macOS | `sh ./mvnw -Pdesarrollo clean spring-boot:run` |

El perfil `desarrollo` recompila la aplicación y aplica las migraciones pendientes. Cuando Spring confirme el arranque, abre [127.0.0.1:8080](http://127.0.0.1:8080). Puedes cargar [datos ficticios de demostración](db/DATOS-PRUEBA.md) en una base local de ensayo.

## Pruebas

Ejecuta `.\mvnw.cmd test` en Windows o `sh ./mvnw test` en Linux y macOS para la suite con H2. La guía explica cómo ejecutar también los casos de PostgreSQL 18 y probar los flujos desde el navegador. [Guía de pruebas](src/test/GUIA-DE-PRUEBAS.md)

## Guías para desarrolladores

- [Configuración local, correo y proveedores externos](config/README.md)
- [Base de datos, migraciones y recuperación de instalaciones heredadas](db/README.md)
- [Código Java, recursos web y mantenimiento de cuentas](src/main/README.md)

## Créditos del proyecto legado

El desarrollo de esta versión partió del proyecto que me legaron estas dos personas.

- [@ebervillacorta649-debug](https://github.com/ebervillacorta649-debug)
- [@CiberGirl](https://github.com/sharoncsara2005-arch)

Licencia [MIT](LICENSE).
