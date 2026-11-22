package pe.utp.myhome.catalogo;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.RepositorioInmuebles;
import pe.utp.myhome.inmuebles.TipoVivienda;

/** Consulta pública heredada. Las escrituras pertenecen a los servicios de cada módulo. */
@Service
@Transactional(readOnly = true)
public class ServicioCatalogo {
    private final RepositorioInmuebles inmuebles;

    public ServicioCatalogo(RepositorioInmuebles inmuebles) { this.inmuebles = inmuebles; }

    public List<Inmueble> listarPublicos() { return inmuebles.listarPublicos(); }

    public List<Inmueble> filtrar(List<Inmueble> catalogo, String modalidad, TipoVivienda tipo, String zona, Double presupuesto,
                                 Integer habitaciones, String perfil, Integer hijos, Integer mascotas) {
        if (presupuesto != null && (!Double.isFinite(presupuesto) || presupuesto < 0)
                || habitaciones != null && habitaciones < 0 || hijos != null && hijos < 0
                || mascotas != null && mascotas < 0) {
            throw ExcepcionOperacion.datosInvalidos("Los filtros deben contener valores válidos.");
        }
        BigDecimal maximo = presupuesto == null ? null : BigDecimal.valueOf(presupuesto);
        return catalogo.stream()
                .filter(inmueble -> cualquiera(modalidad, "TODOS") || modalidad.equalsIgnoreCase(inmueble.getTipoOperacion()))
                .filter(inmueble -> tipo == null || tipo == inmueble.tipoVivienda())
                .filter(inmueble -> cualquiera(zona, "TODAS") || zona.equalsIgnoreCase(inmueble.getZonaSjl()))
                .filter(inmueble -> maximo == null || maximo.signum() == 0 || inmueble.getPrecioMensualSoles().compareTo(maximo) <= 0)
                .filter(inmueble -> habitaciones == null || habitaciones == 0
                        || (habitaciones >= 3 ? inmueble.getHabitaciones() >= habitaciones : habitaciones.equals(inmueble.getHabitaciones())))
                .filter(inmueble -> cualquiera(perfil, "TODOS")
                        || inmueble.perfilVisible().toLowerCase(Locale.ROOT).contains(perfil.toLowerCase(Locale.ROOT)))
                .filter(inmueble -> hijos == null || inmueble.capacidadHijos() >= hijos)
                .filter(inmueble -> mascotas == null || inmueble.capacidadMascotas() >= mascotas)
                .toList();
    }

    private boolean cualquiera(String valor, String todos) {
        return valor == null || valor.isBlank() || todos.equalsIgnoreCase(valor);
    }
}
