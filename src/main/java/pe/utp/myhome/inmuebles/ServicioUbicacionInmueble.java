package pe.utp.myhome.inmuebles;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.alquileres.RepositorioAlquileres;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.seguridad.ServicioSesion;
import pe.utp.myhome.ubicaciones.TerritorioSjl;

@Service
public class ServicioUbicacionInmueble {
    private final RepositorioInmuebles inmuebles;
    private final RepositorioHistorialAnuncios movimientos;
    private final RepositorioAlquileres alquileres;
    private final ServicioSesion sesiones;
    private final TerritorioSjl territorio;

    public ServicioUbicacionInmueble(RepositorioInmuebles inmuebles, RepositorioHistorialAnuncios movimientos,
                                    RepositorioAlquileres alquileres, ServicioSesion sesiones, TerritorioSjl territorio) {
        this.inmuebles = inmuebles;
        this.movimientos = movimientos;
        this.alquileres = alquileres;
        this.sesiones = sesiones;
        this.territorio = territorio;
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
        territorio.validar(datos.latitud(), datos.longitud(), datos.confirmarUbicacion());
        if (inmueble.isUbicacionConfirmada() && datos.latitud().equals(inmueble.getLatitud())
                && datos.longitud().equals(inmueble.getLongitud())) { return; }
        String anterior = inmueble.isUbicacionConfirmada()
                ? String.format(Locale.ROOT, "Punto anterior: %.7f, %.7f. ", inmueble.getLatitud(), inmueble.getLongitud())
                : "Primera ubicación confirmada. ";
        inmueble.setLatitud(datos.latitud());
        inmueble.setLongitud(datos.longitud());
        inmueble.setUbicacionConfirmada(true);
        inmueble.setSelloVerificacion("PENDIENTE DE VALIDACIÓN");
        inmueble.setIdRevisor(null);
        inmueble.setFechaRevision(null);
        inmueble.setMotivoRechazo(null);
        String observacion = anterior + String.format(Locale.ROOT,
                "Punto enviado: %.7f, %.7f. Pendiente de revisión; las visitas existentes conservan sus datos.", datos.latitud(), datos.longitud());
        movimientos.save(new EventoAnuncio(inmueble, propietario, "UBICACION", observacion, OffsetDateTime.now(ZoneOffset.UTC)));
        inmuebles.saveAndFlush(inmueble);
    }
}
