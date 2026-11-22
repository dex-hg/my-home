package pe.utp.myhome.inmuebles;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.alquileres.RepositorioAlquileres;
import pe.utp.myhome.archivos.ServicioCotejoSustento;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.seguridad.ServicioSesion;

@Service
public class ServicioFichaVivienda {
    private final RepositorioInmuebles inmuebles;
    private final ServicioSesion sesiones;
    private final RepositorioAlquileres propuestas;
    private final RepositorioHistorialAnuncios movimientos;
    private final ServicioCotejoSustento cotejo;

    public record Edicion(Integer areaM2, Integer habitaciones, DatosFichaVivienda ficha) {
        public static Edicion desde(Inmueble inmueble) {
            return new Edicion(inmueble.getAreaM2(), inmueble.getHabitaciones(), DatosFichaVivienda.desde(inmueble.getFichaVivienda()));
        }
    }

    ServicioFichaVivienda(RepositorioInmuebles inmuebles, ServicioSesion sesiones, RepositorioAlquileres propuestas,
                          RepositorioHistorialAnuncios movimientos, ServicioCotejoSustento cotejo) {
        this.inmuebles = inmuebles;
        this.sesiones = sesiones;
        this.propuestas = propuestas;
        this.movimientos = movimientos;
        this.cotejo = cotejo;
    }

    @Transactional(readOnly = true)
    public Inmueble consultar(Long identificador) {
        Long titular = sesiones.exigirRol("PROPIETARIO").getIdUsuario();
        Validaciones.identificador(identificador);
        var inmueble = inmuebles.findById(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        exigirEdicion(inmueble, titular);
        return inmueble;
    }

    @Transactional
    boolean actualizar(Long identificador, Long version, Edicion datos) {
        Long titular = sesiones.exigirRol("PROPIETARIO").getIdUsuario();
        Validaciones.identificador(identificador);
        var inmueble = inmuebles.buscarBloqueado(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        exigirEdicion(inmueble, titular);
        var propietario = sesiones.bloquearUsuario();
        ServicioInmuebles.exigirVersion(inmueble, version);

        if (datos == null || datos.ficha() == null) { throw ExcepcionOperacion.datosInvalidos("Completa los datos de la ficha."); }
        var ficha = DatosFichaVivienda.validar(datos.ficha(), datos.areaM2(), datos.habitaciones(), false);
        boolean requiereRevision = !Objects.equals(inmueble.getAreaM2(), datos.areaM2())
                || !Objects.equals(inmueble.getHabitaciones(), datos.habitaciones())
                || inmueble.tipoVivienda() != (ficha == null ? null : ficha.tipoVivienda());
        if (!requiereRevision && Objects.equals(ficha, inmueble.getFichaVivienda())) { return false; }
        if (requiereRevision && propuestas.buscarVigente(identificador).isPresent()) {
            throw ExcepcionOperacion.conflicto("Resuelve la propuesta de alquiler antes de cambiar el tipo, el área o los dormitorios.");
        }

        inmueble.actualizarFicha(ficha);
        inmueble.setAreaM2(datos.areaM2());
        inmueble.setHabitaciones(datos.habitaciones());
        if (requiereRevision) {
            inmueble.enviarARevision();
            cotejo.programar(inmueble);
        }
        movimientos.save(new EventoAnuncio(inmueble, propietario, "FICHA", requiereRevision
                ? "Los datos físicos cambiaron y se enviaron a revisión." : null, OffsetDateTime.now(ZoneOffset.UTC)));
        return requiereRevision;
    }

    private void exigirEdicion(Inmueble inmueble, Long titular) {
        if (!titular.equals(inmueble.getIdPropietario())) { throw ExcepcionOperacion.noEncontrado(); }
        if (!inmueble.estaDisponible() || Inmueble.RECHAZADO.equals(inmueble.getSelloVerificacion())) {
            throw ExcepcionOperacion.conflicto("Usa la corrección del anuncio rechazado. Los inmuebles alquilados solo admiten consulta.");
        }
    }
}
