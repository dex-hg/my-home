package pe.utp.myhome.cuenta;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import pe.utp.myhome.correo.CorreoTransaccional;
import pe.utp.myhome.correo.PlantillasCorreo;
import pe.utp.myhome.correo.PlantillasCorreo.Accion;

@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class ProcesadorRestablecimiento {
    private static final int CAPACIDAD = 128;
    private static final int LOTE = 5;
    private static final Logger REGISTRO = LoggerFactory.getLogger(ProcesadorRestablecimiento.class);

    private final ServicioRestablecimiento restablecimiento;
    private final CorreoTransaccional correo;
    private final PlantillasCorreo plantillas;
    private final Clock reloj;
    private final ArrayBlockingQueue<Solicitud> solicitudes = new ArrayBlockingQueue<>(CAPACIDAD);
    // Solo el programador de recuperación accede a esta cola. El enlace se conserva aquí en memoria.
    private final PriorityQueue<Entrega> reintentos = new PriorityQueue<>(Comparator.comparing(Entrega::siguiente));

    private record Solicitud(String correo, Instant venceEn) {
        @Override public String toString() { return "Solicitud[datos protegidos]"; }
    }

    private record Entrega(Long id, CorreoTransaccional.Envio mensaje, int intento, Instant siguiente) { }

    ProcesadorRestablecimiento(ServicioRestablecimiento restablecimiento, CorreoTransaccional correo, PlantillasCorreo plantillas,
                               @Qualifier("relojCorreo") Clock reloj) {
        this.restablecimiento = restablecimiento;
        this.correo = correo;
        this.plantillas = plantillas;
        this.reloj = reloj;
    }

    void solicitar(String destino) {
        if (correo.disponible()) { solicitudes.offer(new Solicitud(destino, reloj.instant().plusSeconds(180))); }
    }

    @Scheduled(scheduler = "programadorRecuperacion", fixedDelayString = "${myhome.correo.intervalo-recuperacion:PT2S}",
            initialDelayString = "${myhome.correo.intervalo-recuperacion:PT2S}")
    void procesar() {
        for (int procesadas = 0; procesadas < LOTE && !solicitudes.isEmpty(); procesadas++) {
            var solicitud = solicitudes.remove();
            if (!solicitud.venceEn().isAfter(reloj.instant())) { continue; }
            try {
                var emision = restablecimiento.emitir(solicitud.correo());
                if (emision != null) { entregar(preparar(emision)); }
            } catch (DataAccessException excepcion) {
                REGISTRO.warn("No se pudo procesar una solicitud de recuperación.");
            }
        }
        for (int procesados = 0; procesados < LOTE && !reintentos.isEmpty()
                && !reintentos.element().siguiente().isAfter(reloj.instant()); procesados++) {
            entregar(reintentos.remove());
        }
    }

    @Scheduled(scheduler = "programadorRecuperacion", initialDelayString = "PT1H", fixedDelayString = "PT1H")
    void depurar() { restablecimiento.depurarVencidos(); }

    private Entrega preparar(ServicioRestablecimiento.Emision emision) {
        var accion = new Accion("Restablecer contraseña", correo.enlace("/recuperar-contrasena/enlace#token=" + emision.token()));
        var contenido = plantillas.crear("Restablece tu contraseña de My Home", List.of(
                "Solicitaste restablecer la contraseña de tu cuenta. Usa el enlace para elegir una nueva contraseña.",
                "El enlace dura " + ServicioRestablecimiento.MINUTOS_VIGENCIA + " minutos y se puede usar una sola vez. Vence el "
                        + PlantillasCorreo.fechaLima(emision.venceEn()) + ".",
                "Si no solicitaste este cambio, puedes ignorar este correo."), accion);
        return new Entrega(emision.id(), correo.preparar(emision.destino(), contenido, "recuperacion/" + UUID.randomUUID()),
                1, reloj.instant());
    }

    private void entregar(Entrega entrega) {
        try {
            if (!restablecimiento.disponible(entrega.id())) { return; }
            if (correo.enviar(entrega.mensaje()) == CorreoTransaccional.Resultado.REINTENTAR) { reprogramar(entrega); }
        } catch (DataAccessException excepcion) {
            reprogramar(entrega);
        }
    }

    private void reprogramar(Entrega entrega) {
        if (entrega.intento() >= 4 || reintentos.size() >= CAPACIDAD) { return; }
        long espera = 15L << (entrega.intento() - 1);
        reintentos.add(new Entrega(entrega.id(), entrega.mensaje(), entrega.intento() + 1, reloj.instant().plusSeconds(espera)));
    }
}
