package pe.utp.myhome.catalogo;

import java.math.BigDecimal;
import java.util.Locale;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.TipoVivienda;

public record FiltrosCatalogo(String modalidad, TipoVivienda tipo, String zona, Double presupuesto,
                             Integer habitaciones, String perfil, Integer hijos, Integer mascotas,
                             EstacionMetro estacion, Integer radio) {
    public FiltrosCatalogo {
        if (presupuesto != null && (!Double.isFinite(presupuesto) || presupuesto < 0 || presupuesto > 99_999_999.99)
                || habitaciones != null && habitaciones < 0 || hijos != null && hijos < 0
                || mascotas != null && mascotas < 0 || demasiadoLargo(modalidad)
                || demasiadoLargo(zona) || demasiadoLargo(perfil)) {
            throw ExcepcionOperacion.datosInvalidos("Los filtros deben contener valores válidos.");
        }
        radio = estacion == null ? null : radio == null ? EstacionMetro.RADIO_PREDETERMINADO : radio;
        if (radio != null && (radio < 100 || radio > 5_000)) {
            throw ExcepcionOperacion.datosInvalidos("El radio debe estar entre 100 y 5 000 metros.");
        }
    }

    public boolean coincide(Inmueble inmueble) {
        return (cualquiera(modalidad, "TODOS") || modalidad.equalsIgnoreCase(inmueble.getTipoOperacion()))
                && (tipo == null || tipo == inmueble.tipoVivienda())
                && (cualquiera(zona, "TODAS") || zona.equalsIgnoreCase(inmueble.getZonaSjl()))
                && (presupuesto == null || presupuesto == 0
                        || inmueble.getPrecioMensualSoles().compareTo(BigDecimal.valueOf(presupuesto)) <= 0)
                && (habitaciones == null || habitaciones == 0
                        || (habitaciones >= 3 ? inmueble.getHabitaciones() >= habitaciones : habitaciones.equals(inmueble.getHabitaciones())))
                && (cualquiera(perfil, "TODOS")
                        || inmueble.perfilVisible().toLowerCase(Locale.ROOT).contains(perfil.toLowerCase(Locale.ROOT)))
                && (hijos == null || inmueble.capacidadHijos() >= hijos)
                && (mascotas == null || inmueble.capacidadMascotas() >= mascotas)
                && cercaDeEstacion(inmueble);
    }

    private boolean cercaDeEstacion(Inmueble inmueble) {
        if (estacion == null) { return true; }
        Double distancia = estacion.distancia(inmueble);
        return distancia != null && distancia <= radio;
    }

    private static boolean cualquiera(String valor, String todos) {
        return valor == null || valor.isBlank() || todos.equalsIgnoreCase(valor);
    }

    private static boolean demasiadoLargo(String valor) { return valor != null && valor.length() > 80; }
}
