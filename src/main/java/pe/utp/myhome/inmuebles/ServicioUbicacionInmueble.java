package pe.utp.myhome.inmuebles;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.alquileres.RepositorioAlquileres;
import pe.utp.myhome.archivos.ServicioCotejoSustento;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.seguridad.ServicioSesion;

@Service
public class ServicioUbicacionInmueble {
    private final RepositorioInmuebles inmuebles;
    private final RepositorioHistorialAnuncios movimientos;
    private final RepositorioAlquileres alquileres;
    private final ServicioSesion sesiones;
    private final ReglasUbicacion ubicaciones;
    private final ServicioCotejoSustento cotejo;

    public ServicioUbicacionInmueble(RepositorioInmuebles inmuebles, RepositorioHistorialAnuncios movimientos,
                                    RepositorioAlquileres alquileres, ServicioSesion sesiones, ReglasUbicacion ubicaciones,
                                    ServicioCotejoSustento cotejo) {
        this.inmuebles = inmuebles;
        this.movimientos = movimientos;
        this.alquileres = alquileres;
        this.sesiones = sesiones;
        this.ubicaciones = ubicaciones;
        this.cotejo = cotejo;
    }

    @Transactional(readOnly = true)
    public Inmueble consultar(Long identificador) {
        var usuario = sesiones.exigirUsuario();
        Validaciones.identificador(identificador);
        Inmueble inmueble = inmuebles.findById(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        if (!"ADMIN".equals(usuario.getRol()) && !("PROPIETARIO".equals(usuario.getRol())
                && usuario.getIdUsuario().equals(inmueble.getIdPropietario()))) {
            throw ExcepcionOperacion.noEncontrado();
        }
        return inmueble;
    }

    @Transactional
    public void actualizar(Long identificador, Long version, DatosUbicacion datos) {
        var propietario = sesiones.exigirRol("PROPIETARIO");
        Validaciones.identificador(identificador);
        Inmueble inmueble = inmuebles.buscarBloqueado(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        if (!propietario.getIdUsuario().equals(inmueble.getIdPropietario())) { throw ExcepcionOperacion.noEncontrado(); }
        if (version == null || version < 0) { throw ExcepcionOperacion.datosInvalidos("La versión del anuncio no es válida."); }
        if (!version.equals(inmueble.getVersion())) {
            throw ExcepcionOperacion.conflicto("El anuncio cambió desde que lo abriste. Revisa su ubicación antes de guardar.");
        }
        if (!inmueble.estaDisponible() || alquileres.buscarVigente(identificador).isPresent()) {
            throw ExcepcionOperacion.conflicto("Resuelve o retira la propuesta de alquiler antes de cambiar la ubicación. Un inmueble alquilado no admite cambios.");
        }
        if (Inmueble.RECHAZADO.equals(inmueble.getSelloVerificacion())) {
            throw ExcepcionOperacion.conflicto("Usa «Corregir y reenviar» para actualizar un anuncio rechazado y atender sus observaciones.");
        }
        if (datos == null) { throw ExcepcionOperacion.datosInvalidos("Selecciona la ubicación del inmueble."); }
        if (!ubicaciones.corregir(inmueble, datos)) { return; }
        inmueble.enviarARevision();
        cotejo.programar(inmueble);
        movimientos.save(new EventoAnuncio(inmueble, propietario, "UBICACION",
                "Dirección enviada a revisión: " + inmueble.getDireccionReferencia(), OffsetDateTime.now(ZoneOffset.UTC)));
    }
}
