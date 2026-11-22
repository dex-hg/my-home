package pe.utp.myhome.inmuebles;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.alquileres.Alquiler;
import pe.utp.myhome.alquileres.RepositorioRegistrosAlquiler;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.seguridad.ServicioSesion;

@Service
class ServicioVigenciaAnuncio {
    enum Operacion {
        PAUSAR("PAUSA", "Pausaste el anuncio. Conservas las citas y propuestas existentes."),
        CONFIRMAR("CONFIRMACION", "Confirmaste que el inmueble sigue disponible."),
        REACTIVAR("REACTIVACION", "Reactivaste el anuncio. Ya figura en el catálogo.");

        final String evento;
        final String mensaje;
        Operacion(String evento, String mensaje) {
            this.evento = evento;
            this.mensaje = mensaje;
        }
    }

    private final RepositorioInmuebles inmuebles;
    private final RepositorioHistorialAnuncios movimientos;
    private final ServicioSesion sesiones;
    private final RepositorioRegistrosAlquiler alquileres;

    ServicioVigenciaAnuncio(RepositorioInmuebles inmuebles, RepositorioHistorialAnuncios movimientos, ServicioSesion sesiones,
                           RepositorioRegistrosAlquiler alquileres) {
        this.inmuebles = inmuebles;
        this.movimientos = movimientos;
        this.sesiones = sesiones;
        this.alquileres = alquileres;
    }

    @Transactional
    void registrar(Long identificador, Long version, Operacion operacion) {
        Long titular = sesiones.exigirRol("PROPIETARIO").getIdUsuario();
        Validaciones.identificador(identificador);
        var anuncio = inmuebles.buscarBloqueado(identificador).filter(inmueble -> titular.equals(inmueble.getIdPropietario()))
                .orElseThrow(ExcepcionOperacion::noEncontrado);
        var propietario = sesiones.bloquearUsuario();
        ServicioInmuebles.exigirVersion(anuncio, version);
        OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
        if (!ServicioInmuebles.ofertaAprobada(anuncio) || !ServicioInmuebles.tieneDatosPublicos(anuncio)
                || !ServicioInmuebles.titularHabilitado(propietario, ahora)) {
            throw ExcepcionOperacion.conflicto("El anuncio debe estar aprobado y disponible para gestionar su vigencia.");
        }
        if (anuncio.isPausado() != (operacion == Operacion.REACTIVAR)) {
            throw ExcepcionOperacion.conflicto(anuncio.isPausado() ? "Reactiva el anuncio para confirmar su disponibilidad."
                    : "El anuncio ya está activo.");
        }
        switch (operacion) {
            case PAUSAR -> anuncio.pausar(ahora);
            case CONFIRMAR -> anuncio.confirmarDisponibilidad(ahora);
            case REACTIVAR -> {
                anuncio.reactivar(ahora);
                alquileres.findFirstByIdInmuebleAndEstadoOrderByFinalizadoEnDescIdAlquilerDesc(identificador, Alquiler.FINALIZADO)
                        .ifPresent(alquiler -> alquiler.registrarReapertura(titular, ahora));
            }
        }
        movimientos.save(new EventoAnuncio(anuncio, propietario, operacion.evento, null, ahora));
    }
}
