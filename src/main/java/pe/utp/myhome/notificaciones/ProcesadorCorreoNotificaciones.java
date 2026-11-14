package pe.utp.myhome.notificaciones;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import pe.utp.myhome.correo.CorreoTransaccional;

@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class ProcesadorCorreoNotificaciones {
    private final ServicioEnviosNotificacion envios;
    private final CorreoTransaccional correo;

    ProcesadorCorreoNotificaciones(ServicioEnviosNotificacion envios, CorreoTransaccional correo) {
        this.envios = envios;
        this.correo = correo;
    }

    @Scheduled(fixedDelayString = "${myhome.correo.intervalo-avisos:PT15S}", initialDelayString = "${myhome.correo.intervalo-avisos:PT15S}")
    void procesar() {
        if (!correo.disponible()) { return; }
        for (int indice = 0; indice < 10; indice++) {
            var tarea = envios.tomar();
            if (tarea == null) { return; }
            String texto = tarea.detalleVeto() == null
                    ? tarea.asunto() + "\n\nInicia sesión en My Home para ver el detalle.\n"
                            + correo.enlace("/notificaciones/enlace?id=" + tarea.id())
                    : tarea.detalleVeto();
            envios.terminar(tarea, correo.enviar(tarea.destino(), tarea.asunto() + " | My Home", texto, tarea.clave()));
        }
    }
}
