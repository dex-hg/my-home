package pe.utp.myhome.notificaciones;

import java.util.List;
import org.springframework.stereotype.Component;
import pe.utp.myhome.correo.CorreoTransaccional;
import pe.utp.myhome.correo.PlantillasCorreo;
import pe.utp.myhome.correo.PlantillasCorreo.Accion;

@Component
class PlantillasAvisos {
    private final CorreoTransaccional correo;
    private final PlantillasCorreo plantillas;

    PlantillasAvisos(CorreoTransaccional correo, PlantillasCorreo plantillas) {
        this.correo = correo;
        this.plantillas = plantillas;
    }

    CorreoTransaccional.Envio preparar(Notificacion aviso, EnvioNotificacion envio) {
        var contenido = switch (aviso.getTipo()) {
            case VISITA_RESERVADA -> new Aviso("Tienes una nueva visita agendada", "Abrir mi agenda",
                    envio.detalleCorreo() == null ? "Reservaron una visita a una de tus publicaciones. Consulta su fecha y hora en tu agenda."
                            : "Reservaron una visita para el " + envio.detalleCorreo() + " (hora de Lima). Consulta los detalles en tu agenda.");
            case VISITA_CANCELADA_AL_PROPIETARIO -> new Aviso("Cancelaron una visita de tu agenda", "Abrir mi agenda",
                    "Una visita de tu agenda se canceló. El registro está disponible en tu historial.");
            case VISITA_CANCELADA_AL_VISITANTE -> new Aviso("Tu visita programada se canceló", "Revisar mis visitas",
                    "Una de tus visitas se canceló. Consulta qué cita cambió en tu historial.");
            case VISITA_CANCELADA_POR_RECHAZO -> new Aviso("Tu visita se canceló por el retiro del anuncio", "Revisar mis visitas",
                    "Retiramos de publicación el anuncio asociado a tu visita. Puedes consultar la cita en tu historial.");
            case VISITA_CANCELADA_POR_ALQUILER -> new Aviso("Tu visita se canceló por un alquiler confirmado", "Revisar mis visitas",
                    "El inmueble de tu visita se alquiló. Consulta la cancelación en tu historial.");
            case VISITA_VETO_AGENDA -> new Aviso("Administración canceló una visita de tu agenda", "Abrir mi agenda",
                    "Administración canceló una visita por un veto de cuenta. Consulta el registro en tu agenda.");
            case VISITA_VETO_VISITANTE -> new Aviso("Administración canceló una de tus visitas", "Revisar mis visitas",
                    "Administración canceló una visita por un veto de cuenta. Consulta el registro en Mis visitas.");
            case VISITA_UBICACION_CORREGIDA -> new Aviso("Cambió la ubicación de una de tus visitas", "Revisar mis visitas",
                    "La Mesa actualizó la ubicación aprobada de una visita. Revisa la nueva dirección en Mis visitas.");
            case ANUNCIO_APROBADO -> new Aviso("Tu anuncio fue aprobado", "Ver mi publicación",
                    envio.detalleCorreo() == null ? "La Mesa aprobó tu anuncio en My Home."
                            : "La Mesa aprobó tu anuncio «" + envio.detalleCorreo() + "».",
                    "Consulta su estado y gestiona la disponibilidad desde Mis publicaciones.");
            case ANUNCIO_RECHAZADO -> new Aviso("La Mesa rechazó tu anuncio", "Revisar la decisión",
                    "La Mesa registró su decisión. Abre el historial de tu anuncio para ver el motivo y su seguimiento.");
            case PROPUESTA_RECIBIDA -> new Aviso("Tienes una propuesta de alquiler", "Revisar propuesta",
                    "Recibiste una propuesta de alquiler. Inicia sesión para revisar las condiciones y responder.");
            case PROPUESTA_ACEPTADA -> new Aviso("Confirmaron tu propuesta de alquiler", "Ver la confirmación",
                    "La persona que recibió tu propuesta confirmó el alquiler. Puedes revisar el acuerdo desde tu agenda.");
            case PROPUESTA_RECHAZADA -> new Aviso("Rechazaron tu propuesta de alquiler", "Ver la respuesta",
                    "La persona que recibió tu propuesta decidió rechazarla. La respuesta quedó registrada en tu agenda.");
            case PROPUESTA_RETIRADA -> new Aviso("Retiraron una propuesta de alquiler", "Revisar propuesta",
                    "El propietario retiró una propuesta que te había enviado. Consulta el estado en Mis visitas.");
            case PROPUESTA_VETO_DUENO -> new Aviso("Administración retiró una propuesta de tu agenda", "Abrir mi agenda",
                    "Administración retiró una propuesta por un veto de cuenta. Puedes consultar el registro en tu agenda.");
            case PROPUESTA_VETO_INQUILINO -> new Aviso("Administración retiró una propuesta que recibiste", "Revisar propuesta",
                    "Administración retiró una propuesta por un veto de cuenta. Puedes consultar el registro en Mis visitas.");
            case CUENTA_VETADA -> new Aviso("My Home aplicó un veto temporal a tu cuenta", null,
                    aviso.getContenido(), "Si necesitas ayuda, comunícate con el equipo de My Home por el canal de soporte del piloto.");
            case CONTRASENA_RESTABLECIDA -> new Aviso("Tu contraseña de My Home se actualizó", null,
                    "La contraseña de tu cuenta se restableció. Las sesiones anteriores quedaron cerradas.",
                    "Si no reconoces este cambio, ponte en contacto con el equipo de My Home que te dio acceso.");
            case COINCIDENCIA_BUSQUEDA -> new Aviso("Encontramos un anuncio para tus búsquedas", "Ver el anuncio",
                    aviso.getContenido(), "Puedes cambiar las alertas de cada búsqueda y tus preferencias de correo en My Home.");
            case MENSAJE_CHAT, REPORTE_CHAT -> throw new IllegalStateException("Este aviso no se envía por correo.");
        };
        Accion accion = contenido.accion() == null ? plantillas.soporte()
                : new Accion(contenido.accion(), enlacePrivado(aviso));
        return correo.preparar(envio.destino(), plantillas.crear(contenido.asunto(), contenido.parrafos(), accion), envio.clave());
    }

    CorreoTransaccional.Envio legado(Notificacion aviso, EnvioNotificacion envio) {
        String texto = aviso.getTipo() == TipoNotificacion.CUENTA_VETADA ? aviso.getContenido()
                : aviso.getTitulo() + "\n\nInicia sesión en My Home para ver el detalle.\n" + enlacePrivado(aviso);
        return correo.prepararReintentoLegado(envio.destino(), aviso.getTitulo() + " | My Home", texto, envio.clave());
    }

    private String enlacePrivado(Notificacion aviso) {
        return correo.enlace("/notificaciones/enlace?id=" + aviso.getIdNotificacion());
    }

    private record Aviso(String asunto, String accion, List<String> parrafos) {
        Aviso(String asunto, String accion, String... parrafos) { this(asunto, accion, List.of(parrafos)); }
    }
}
