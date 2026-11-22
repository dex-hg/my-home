package pe.utp.myhome.catalogo;

import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.inmuebles.RepositorioInmuebles;
import pe.utp.myhome.seguridad.ServicioSesion;

@Service
@Transactional(readOnly = true)
public class ServicioBusquedas {
    private static final int LIMITE = 20;
    private final RepositorioBusquedas busquedas;
    private final RepositorioInmuebles inmuebles;
    private final ServicioSesion sesiones;

    ServicioBusquedas(RepositorioBusquedas busquedas, RepositorioInmuebles inmuebles, ServicioSesion sesiones) {
        this.busquedas = busquedas;
        this.inmuebles = inmuebles;
        this.sesiones = sesiones;
    }

    List<BusquedaGuardada> listar() {
        return busquedas.findByIdCuentaOrderByIdBusquedaDesc(sesiones.exigirUsuario().getIdUsuario());
    }

    BusquedaGuardada consultar(Long busqueda) { return propia(busqueda, sesiones.exigirUsuario().getIdUsuario()); }

    @Transactional
    void guardar(Long busqueda, Long version, String nombre, String regreso, boolean alertas) {
        String nombreValidado = Validaciones.texto(nombre, 1, 80, "nombre de la búsqueda");
        String ruta = RutasCatalogo.deBusquedaGuardada(regreso);
        Long cuenta = sesiones.bloquearUsuario().getIdUsuario();
        if (busqueda == null) {
            if (busquedas.findByIdCuentaOrderByIdBusquedaDesc(cuenta).size() >= LIMITE) {
                throw ExcepcionOperacion.conflicto("Puedes guardar hasta 20 búsquedas. Elimina una para guardar otra.");
            }
            busquedas.save(new BusquedaGuardada(cuenta, nombreValidado, ruta, alertas));
        } else {
            BusquedaGuardada guardada = propia(busqueda, cuenta);
            if (!Objects.equals(version, guardada.getVersion())) {
                throw ExcepcionOperacion.conflicto("La búsqueda cambió. Vuelve a abrirla para actualizar sus filtros.");
            }
            guardada.actualizar(nombreValidado, ruta, alertas);
        }
    }

    @Transactional
    void cambiarAlertas(Long busqueda, boolean activas) {
        propia(busqueda, sesiones.bloquearUsuario().getIdUsuario()).cambiarAlertas(activas);
    }

    @Transactional
    void eliminar(Long busqueda) {
        busquedas.delete(propia(busqueda, sesiones.bloquearUsuario().getIdUsuario()));
    }

    public boolean coincideConAlerta(Long cuenta, Long anuncio) {
        var criterios = filtrosConAlertas(cuenta);
        return !criterios.isEmpty() && inmuebles.listarPublicosEntre(List.of(anuncio)).stream()
                .filter(inmueble -> !cuenta.equals(inmueble.getIdPropietario()))
                .anyMatch(inmueble -> criterios.stream().anyMatch(filtros -> filtros.coincide(inmueble)));
    }

    List<FiltrosCatalogo> filtrosConAlertas(Long cuenta) {
        return busquedas.findByIdCuentaAndAlertasTrue(cuenta).stream()
                .map(busqueda -> RutasCatalogo.leerFiltros(busqueda.getRuta())).toList();
    }

    private BusquedaGuardada propia(Long busqueda, Long cuenta) {
        Validaciones.identificador(busqueda);
        return busquedas.findByIdBusquedaAndIdCuenta(busqueda, cuenta).orElseThrow(ExcepcionOperacion::noEncontrado);
    }
}
