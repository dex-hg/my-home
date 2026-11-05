package pe.utp.myhome.catalogo;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.RepositorioInmuebles;
import pe.utp.myhome.inmuebles.ServicioInmuebles;

/** Consulta pública heredada. Las escrituras pertenecen a los servicios de cada módulo. */
@Service
@Transactional(readOnly = true)
public class ServicioCatalogo {
    private final RepositorioInmuebles inmuebles;

    public ServicioCatalogo(RepositorioInmuebles inmuebles) { this.inmuebles = inmuebles; }

    public List<Inmueble> listarPublicos() {
        return inmuebles.listarPublicos().stream()
                .filter(inmueble -> inmueble.getTitulo() != null && inmueble.getZonaSjl() != null
                        && inmueble.getPrecioMensualSoles() != null && inmueble.getPrecioMensualSoles().signum() > 0
                        && inmueble.getHabitaciones() != null && inmueble.getAreaM2() != null)
                .toList();
    }

    public List<Inmueble> filtrar(List<Inmueble> catalogo, String tipo, String zona, Double presupuesto,
                                 Integer habitaciones, String perfil, Integer hijos, Integer mascotas,
                                 boolean soloVerificados) {
        if (presupuesto != null && (!Double.isFinite(presupuesto) || presupuesto < 0)
                || habitaciones != null && habitaciones < 0 || hijos != null && hijos < 0
                || mascotas != null && mascotas < 0) {
            throw ExcepcionOperacion.datosInvalidos("Los filtros deben contener valores válidos.");
        }
        BigDecimal maximo = presupuesto == null ? null : BigDecimal.valueOf(presupuesto);
        return catalogo.stream()
                .filter(inmueble -> cualquiera(tipo, "TODOS") || tipo.equalsIgnoreCase(inmueble.getTipoOperacion()))
                .filter(inmueble -> cualquiera(zona, "TODAS") || zona.equalsIgnoreCase(inmueble.getZonaSjl()))
                .filter(inmueble -> maximo == null || maximo.signum() == 0 || inmueble.getPrecioMensualSoles().compareTo(maximo) <= 0)
                .filter(inmueble -> habitaciones == null || habitaciones == 0
                        || (habitaciones >= 3 ? inmueble.getHabitaciones() >= habitaciones : habitaciones.equals(inmueble.getHabitaciones())))
                .filter(inmueble -> cualquiera(perfil, "TODOS") || inmueble.getPerfilFamiliar() != null
                        && inmueble.getPerfilFamiliar().toLowerCase(Locale.ROOT).contains(perfil.toLowerCase(Locale.ROOT)))
                .filter(inmueble -> hijos == null || inmueble.getCantidadMaxHijos() != null && inmueble.getCantidadMaxHijos() >= hijos)
                .filter(inmueble -> mascotas == null || inmueble.getCantidadMaxMascotas() != null && inmueble.getCantidadMaxMascotas() >= mascotas)
                .filter(inmueble -> !soloVerificados || ServicioInmuebles.aprobado(inmueble))
                .toList();
    }

    private boolean cualquiera(String valor, String todos) {
        return valor == null || valor.isBlank() || todos.equalsIgnoreCase(valor);
    }
}
