package pe.utp.myhome.archivos;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import pe.utp.myhome.moderacion.AnalizadorFotos;
import pe.utp.myhome.moderacion.AnalizadorFotos.Categoria;
import pe.utp.myhome.moderacion.AnalizadorFotos.Resultado;

@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class ProcesadorModeracionFotos {
    private final ServicioModeracionFotos moderacion;
    private final AnalizadorFotos analizador;

    ProcesadorModeracionFotos(ServicioModeracionFotos moderacion, AnalizadorFotos analizador) {
        this.moderacion = moderacion;
        this.analizador = analizador;
    }

    @Scheduled(scheduler = "programadorModeracion", fixedDelayString = "${myhome.gemini.intervalo:PT5S}",
            initialDelayString = "${myhome.gemini.intervalo:PT5S}")
    void procesar() {
        for (int indice = 0; indice < 6; indice++) {
            var tarea = moderacion.tomar();
            if (tarea == null) { return; }
            Resultado resultado = tarea.jpeg() == null
                    ? new Resultado(Categoria.DUDOSA, false, "No se completó el análisis automático de la fotografía.", null)
                    : analizador.analizar(tarea.jpeg());
            moderacion.finalizar(tarea, resultado);
        }
    }
}
