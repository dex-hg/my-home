# Datos de demostración

[datos_prueba.sql](datos_prueba.sql) añade datos ficticios a una base local de pruebas de My Home.
Requiere al menos V8 y es compatible con V9, sin extensiones adicionales y sin consultar APIs Perú.
No pertenece a las migraciones: My Home no lo ejecuta al arrancar.

## Cargar los datos

1. Prepara una base de pruebas, por ejemplo `myhome_demo`, siguiendo [la instalación nueva](README.md#crear-una-instalación-nueva).
2. Configura My Home para esa base e inicia una vez con `desarrollo` para aplicar las migraciones. Detén la aplicación antes de cargar los datos.
3. Ejecuta el archivo completo con la cuenta dueña de esa base. En PowerShell, desde la raíz del proyecto:

```powershell
& 'C:\Program Files\PostgreSQL\18\bin\psql.exe' -h 127.0.0.1 -p 5432 -U myhome_app -d myhome_demo -W -v ON_ERROR_STOP=1 -f .\db\datos_prueba.sql
```

Adapta la ruta, el puerto, el usuario y el nombre de la base a tu instalación. `-W` solicita la contraseña de PostgreSQL sin guardarla en el archivo. También puedes abrir el SQL en Query Tool de pgAdmin, seleccionar la base de pruebas y ejecutar todo el contenido.

Inicia My Home con esa misma conexión y entra por el formulario habitual. Las cuentas siguientes comparten la contraseña **`MyHome-Demo2026!`**. Reserva estas cuentas para una base local de ensayo. Si cargaste las cuentas después de V15 y la instalación carece de principal, [designa por ID al administrador de demostración](../src/main/README.md#crear-el-administrador-o-restablecer-una-cuenta).

| Correo | Perfil | Recorrido sugerido |
| --- | --- | --- |
| `admin@demo.myhome.invalid` | Administración | Revisar el anuncio pendiente, consultar decisiones y probar invitaciones y vetos tras designar la cuenta principal. |
| `lucia@demo.myhome.invalid` | Propietaria | Corregir el anuncio rechazado, revisar propuestas y ver un alquiler confirmado. |
| `jorge@demo.myhome.invalid` | Propietario | Revisar otra cartera de anuncios y una propuesta retirada. |
| `daniel@demo.myhome.invalid` | Inquilino | Abrir el aviso de una propuesta pendiente y aceptar o rechazar sus importes. |
| `camila@demo.myhome.invalid` | Inquilina | Consultar el retiro de una propuesta y visitas propias. |
| `sofia@demo.myhome.invalid` | Inquilina | Consultar visitas y una cancelación por rechazo del anuncio. |
| `mateo@demo.myhome.invalid` | Inquilino | Ver el registro de un alquiler confirmado. |
| `elena@demo.myhome.invalid` | Inquilina | Abrir el aviso de una visita cancelada por alquiler y consultar una reseña. |

Los DNI `00000001` a `00000008`, los teléfonos, los nombres y las direcciones son ficticios. No se presentan como identidades ni titularidades verificadas. Las imágenes son las fotografías referenciales que admite actualmente el sistema; las coordenadas representan zonas, no domicilios reales.

## Escenarios incluidos

La carga crea 8 cuentas, 11 inmuebles distribuidos entre las ocho zonas del catálogo, 11 visitas, 4 propuestas, 8 avisos, 10 movimientos de revisión, 2 acreditaciones ficticias y 2 reseñas. Hay inmuebles aprobados y disponibles, uno rechazado, uno pendiente y otro alquilado. Las propuestas cubren pendiente, rechazada, retirada y aceptada. Los avisos incluyen registros leídos y sin leer.

Las visitas futuras se calculan desde la fecha de carga en Lima para los siguientes fines de semana, dentro de las cuatro semanas del calendario. Las visitas pasadas permanecen como historial, sin afirmar asistencia. Las fechas guardadas no se desplazan al volver a ejecutar el archivo.

Para comprobar el cierre completo, entra como Daniel y acepta la propuesta de Campoy. Después revisa el aviso de Lucía y la cancelación de la otra visita de Camila. Para comprobar la corrección, entra como Lucía, abre **Mis publicaciones > Corregir y reenviar**, cambia el sustento y envíalo; luego revisa el anuncio y su historial como administración.

Con V9, una reserva nueva avisa al propietario; una cancelación avisa a la otra parte y, si cancela administración, a ambas. Aprobar o rechazar un anuncio genera un aviso para su dueño con acceso a la decisión exacta en el historial. Si el rechazo cancela visitas futuras, los visitantes afectados reciben su propio aviso, sin el motivo privado de revisión. Puedes comprobarlo aprobando el anuncio pendiente de Jorge o reservando un turno libre con Daniel y consultando después la cuenta del propietario. Estos avisos corresponden a movimientos nuevos: las visitas y decisiones que el SQL ya incluye no generan avisos adicionales al arrancar ni al repetir la carga.

## Repetir la carga

El script usa una transacción y los identificadores generados por las secuencias. No requiere que las tablas estén vacías, no reemplaza contraseñas ni modifica registros previos. Si encuentra las ocho cuentas de esta carga, conserva lo que hayas cambiado desde la web y termina sin duplicar escenarios. Dos cargas simultáneas se serializan mediante un bloqueo de la transacción.

Si existe un correo o DNI reservado para la carga sin coincidir con el conjunto esperado, cancela toda la operación e informa del conflicto. No borra cuentas para resolverlo. Si el cliente SQL deja una transacción fallida abierta, ejecuta `ROLLBACK;` antes de continuar.

Para repetir los escenarios desde su estado inicial o renovar sus fechas, crea otra base de pruebas y aplica las migraciones y este archivo. Esta entrega no incluye un borrado automático de los datos de demostración.
