package pe.utp.myhome.archivos;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class ProcesadorCotejoSustento {
    private final ServicioCotejoSustento cotejo;
    private final AnalizadorPartidaRegistral analizador;

    ProcesadorCotejoSustento(ServicioCotejoSustento cotejo, AnalizadorPartidaRegistral analizador) {
        this.cotejo = cotejo;
        this.analizador = analizador;
    }

    @Scheduled(scheduler = "programadorModeracion", fixedDelayString = "${myhome.gemini.intervalo:PT5S}",
            initialDelayString = "${myhome.gemini.intervalo:PT5S}")
    void procesar() {
        var tarea = cotejo.tomar();
        if (tarea != null) {
            var resultado = tarea.datos() == null ? null : analizador.cotejar(tarea.datos());
            cotejo.finalizar(tarea, resultado);
        }
    }
}
