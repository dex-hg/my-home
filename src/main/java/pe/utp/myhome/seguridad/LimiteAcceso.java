package pe.utp.myhome.seguridad;

import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import pe.utp.myhome.compartido.ExcepcionOperacion;

@Component
public class LimiteAcceso {
    private static final int CAPACIDAD = 10_000;
    private static final Duration DURACION = Duration.ofMinutes(1);
    private final Map<String, Ventana> ventanas = new HashMap<>();
    private final Clock reloj = Clock.systemUTC();
    private long depurarDesde;

    public void comprobar(String direccion) {
        if (!permitir(direccion, 10, DURACION)) {
            throw new ExcepcionOperacion(HttpStatus.TOO_MANY_REQUESTS, "Demasiados intentos. Espera un minuto.");
        }
    }

    public synchronized boolean permitir(String clave, int maximo, Duration duracion) {
        long ahora = reloj.millis();
        if (ahora >= depurarDesde) {
            ventanas.values().removeIf(ventana -> ventana.venceEn() <= ahora);
            depurarDesde = ahora + 1_000;
        }
        Ventana ventana = ventanas.get(clave);
        if (ventana == null && ventanas.size() >= CAPACIDAD) { return false; }
        if (ventana == null || ventana.venceEn() <= ahora) {
            ventanas.put(clave, new Ventana(ahora + duracion.toMillis(), 1));
        } else if (ventana.intentos() >= maximo) {
            return false;
        } else {
            ventanas.put(clave, new Ventana(ventana.venceEn(), ventana.intentos() + 1));
        }
        return true;
    }

    private record Ventana(long venceEn, int intentos) { }
}
