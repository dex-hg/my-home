package pe.utp.myhome.seguridad;

import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import pe.utp.myhome.compartido.ExcepcionOperacion;

@Component
public class LimiteAcceso {
    private static final long DURACION = 60_000;
    private final ConcurrentHashMap<String, Ventana> ventanas = new ConcurrentHashMap<>();
    private final Clock reloj = Clock.systemUTC();

    public void comprobar(String direccion) {
        long ahora = reloj.millis();
        if (ventanas.size() >= 10_000) {
            ventanas.entrySet().removeIf(entrada -> ahora - entrada.getValue().inicio() >= DURACION);
            if (ventanas.size() >= 10_000 && !ventanas.containsKey(direccion)) { rechazar(); }
        }
        Ventana ventana = ventanas.compute(direccion, (clave, anterior) ->
                anterior == null || ahora - anterior.inicio() >= DURACION
                        ? new Ventana(ahora, 1) : new Ventana(anterior.inicio(), anterior.intentos() + 1));
        if (ventana.intentos() > 10) { rechazar(); }
    }

    private void rechazar() {
        throw new ExcepcionOperacion(HttpStatus.TOO_MANY_REQUESTS, "Demasiados intentos. Espera un minuto.");
    }

    private record Ventana(long inicio, int intentos) { }
}
