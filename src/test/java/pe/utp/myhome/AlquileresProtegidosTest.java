package pe.utp.myhome;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.OffsetDateTime;
import java.time.temporal.TemporalAdjusters;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import pe.utp.myhome.alquileres.PropuestaAlquiler;
import pe.utp.myhome.alquileres.ServicioAlquileres;
import pe.utp.myhome.catalogo.ServicioCatalogo;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.visitas.CalendarioVisitas;
import pe.utp.myhome.visitas.CitaVisita;
import pe.utp.myhome.visitas.DatosReserva;
import pe.utp.myhome.visitas.ServicioVisitas;
import static org.assertj.core.api.Assertions.*;

class AlquileresProtegidosTest extends PruebasBackendBase {
    @Autowired private ServicioAlquileres alquileres;
    @Autowired private ServicioVisitas visitas;
    @Autowired private ServicioCatalogo catalogo;
    private Usuario propietario;
    private Usuario inquilino;
    private Usuario otroInquilino;
    private Inmueble inmueble;
    private CitaVisita elegida;

    @BeforeEach
    void prepararAlquiler() {
        propietario = cuenta("Propietario del alquiler", "PROPIETARIO");
        inquilino = cuenta("Inquilino elegido", "INQUILINO");
        otroInquilino = cuenta("Otro interesado", "INQUILINO");
        inmueble = propiedad(propietario);
        elegida = iniciarVisita(reservar(inquilino, inmueble, 0));
    }

    @Test
    void proponerGuardaImportesYParticipantesSinCerrarElAnuncio() {
        PropuestaAlquiler propuesta = proponer();
        assertThat(propuesta.getIdPropietario()).isEqualTo(propietario.getIdUsuario());
        assertThat(propuesta.getIdInquilino()).isEqualTo(inquilino.getIdUsuario());
        assertThat(propuesta.getIdCita()).isEqualTo(elegida.getIdCita());
        assertThat(propuesta.getPrecioMensualSoles()).isEqualByComparingTo("1000.00");
        assertThat(propuesta.getGarantiaSoles()).isEqualByComparingTo("1000.00");
        assertThat(propuesta.isPendiente()).isTrue();
        assertThat(inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().estaDisponible()).isTrue();
        assertThat(reservar(otroInquilino, inmueble, 1)).isNotNull();
    }

    @Test
    void aceptarCierraElAlquilerYConservaLasOtrasVisitasConMotivo() {
        CitaVisita futura = reservar(otroInquilino, inmueble, 1);
        CitaVisita pasada = reservar(otroInquilino, inmueble, 2);
        pasada.setInicioVisita(CalendarioVisitas.ahora().minusDays(2));
        citas.saveAndFlush(pasada);
        Inmueble otroInmueble = propiedad(propietario);
        CitaVisita ajena = reservar(otroInquilino, otroInmueble, 0);
        PropuestaAlquiler propuesta = proponer();
        actuarComo(inquilino);
        alquileres.aceptar(propuesta.getIdPropuesta());

        assertThat(propuestas.findById(propuesta.getIdPropuesta()).orElseThrow().isAceptada()).isTrue();
        assertThat(inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getEstadoDisponibilidad()).isEqualTo(Inmueble.ALQUILADO);
        CitaVisita cancelada = citas.findById(futura.getIdCita()).orElseThrow();
        assertThat(cancelada.getEstadoCita()).isEqualTo(CitaVisita.CANCELADA);
        assertThat(cancelada.getMotivoCancelacion()).isEqualTo(CitaVisita.INMUEBLE_ALQUILADO);
        assertThat(cancelada.getIdCancelador()).isEqualTo(inquilino.getIdUsuario());
        assertThat(cancelada.getFechaCancelacion()).isNotNull();
        assertThat(citas.findById(elegida.getIdCita()).orElseThrow().getEstadoCita()).isEqualTo(CitaVisita.CONFIRMADA);
        assertThat(citas.findById(pasada.getIdCita()).orElseThrow().getEstadoCita()).isEqualTo(CitaVisita.CONFIRMADA);
        assertThat(citas.findById(ajena.getIdCita()).orElseThrow().getEstadoCita()).isEqualTo(CitaVisita.CONFIRMADA);
        assertThat(citas.count()).isEqualTo(4);
        assertThat(acreditaciones.count()).isZero();
        assertThat(catalogo.listarPublicos()).extracting(Inmueble::getIdInmueble).doesNotContain(inmueble.getIdInmueble());
        assertThatThrownBy(() -> reservar(otroInquilino, inmueble, 2)).isInstanceOf(ExcepcionOperacion.class);
    }

    @Test
    void aceptarConservaLasCondicionesEnviadasAunqueCambieElAnuncio() {
        PropuestaAlquiler propuesta = proponer();
        inmueble.setPrecioMensualSoles(new BigDecimal("1500.00"));
        inmueble.setGarantiaSoles(new BigDecimal("3000.00"));
        inmuebles.saveAndFlush(inmueble);
        actuarComo(inquilino);
        alquileres.aceptar(propuesta.getIdPropuesta());
        PropuestaAlquiler guardada = propuestas.findById(propuesta.getIdPropuesta()).orElseThrow();
        assertThat(guardada.getPrecioMensualSoles()).isEqualByComparingTo("1000.00");
        assertThat(guardada.getGarantiaSoles()).isEqualByComparingTo("1000.00");
    }

    @Test
    void soloParticipantesAutorizadosPuedenResolverLaPropuesta() {
        PropuestaAlquiler propuesta = proponer();
        assertThatThrownBy(() -> alquileres.aceptar(propuesta.getIdPropuesta())).isInstanceOf(ExcepcionOperacion.class);
        actuarComo(otroInquilino);
        assertThatThrownBy(() -> alquileres.aceptar(propuesta.getIdPropuesta())).isInstanceOf(ExcepcionOperacion.class);
        assertThatThrownBy(() -> alquileres.rechazar(propuesta.getIdPropuesta())).isInstanceOf(ExcepcionOperacion.class);
        actuarComo(cuenta("Otro propietario", "PROPIETARIO"));
        assertThatThrownBy(() -> alquileres.retirar(propuesta.getIdPropuesta())).isInstanceOf(ExcepcionOperacion.class);
        assertThatThrownBy(() -> alquileres.proponer(elegida.getIdCita(), inmueble.getVersion(), acuerdoDePrueba())).isInstanceOf(ExcepcionOperacion.class);
        assertThat(propuestas.findById(propuesta.getIdPropuesta()).orElseThrow().isPendiente()).isTrue();
    }

    @Test
    void unaPropuestaPendienteImpideOtraYElReenvioNoDuplica() {
        CitaVisita otra = reservar(otroInquilino, inmueble, 1);
        PropuestaAlquiler propuesta = proponer();
        assertThat(alquileres.proponer(elegida.getIdCita(), inmueble.getVersion(), acuerdoDePrueba()).getIdPropuesta()).isEqualTo(propuesta.getIdPropuesta());
        assertThatThrownBy(() -> alquileres.proponer(otra.getIdCita(), inmueble.getVersion(), acuerdoDePrueba())).isInstanceOf(ExcepcionOperacion.class);
        assertThat(propuestas.count()).isEqualTo(1);
    }

    @Test
    void retirarORechazarPermiteNuevaPropuestaYConservaElRegistro() {
        PropuestaAlquiler primera = proponer();
        alquileres.retirar(primera.getIdPropuesta());
        alquileres.retirar(primera.getIdPropuesta());
        PropuestaAlquiler segunda = proponer();
        actuarComo(inquilino);
        alquileres.rechazar(segunda.getIdPropuesta());
        alquileres.rechazar(segunda.getIdPropuesta());
        assertThat(proponer().isPendiente()).isTrue();
        assertThat(propuestas.findById(primera.getIdPropuesta()).orElseThrow().getEstado()).isEqualTo(PropuestaAlquiler.RETIRADA);
        assertThat(propuestas.findById(segunda.getIdPropuesta()).orElseThrow().getEstado()).isEqualTo(PropuestaAlquiler.RECHAZADA);
        assertThat(propuestas.count()).isEqualTo(3);
    }

    @Test
    void visitaCanceladaNoPuedeGenerarNiConfirmarPropuestas() {
        PropuestaAlquiler propuesta = propuestaAnteriorALaRegla();
        actuarComo(inquilino);
        visitas.cancelar(elegida.getIdCita());
        assertThatThrownBy(() -> alquileres.aceptar(propuesta.getIdPropuesta())).isInstanceOf(ExcepcionOperacion.class);
        actuarComo(propietario);
        alquileres.retirar(propuesta.getIdPropuesta());
        assertThatThrownBy(() -> alquileres.proponer(elegida.getIdCita(), inmueble.getVersion(), acuerdoDePrueba())).isInstanceOf(ExcepcionOperacion.class);
        assertThat(inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().estaDisponible()).isTrue();
    }

    @Test
    void unaPropuestaEmitidaAntesDelCambioSigueSiendoAceptableAntesDeLaVisita() {
        PropuestaAlquiler propuesta = propuestaAnteriorALaRegla();
        actuarComo(inquilino);
        alquileres.aceptar(propuesta.getIdPropuesta());
        assertThat(propuestas.findById(propuesta.getIdPropuesta()).orElseThrow().isAceptada()).isTrue();
    }

    @Test
    void unaVisitaSinFechaRegistradaQuedaFueraDeLasPropuestasNuevas() {
        elegida.setInicioVisita(null);
        elegida.setFechaHoraVisita("Sábado por la tarde");
        citas.saveAndFlush(elegida);
        assertThatThrownBy(this::proponer).isInstanceOf(ExcepcionOperacion.class).hasMessageContaining("fecha registrada");
        assertThat(propuestas.count()).isZero();
    }

    @Test
    void confirmacionRepetidaNoReabreNiAlteraElCierre() {
        PropuestaAlquiler propuesta = proponer();
        actuarComo(inquilino);
        alquileres.aceptar(propuesta.getIdPropuesta());
        OffsetDateTime fecha = propuestas.findById(propuesta.getIdPropuesta()).orElseThrow().getFechaRespuesta();
        alquileres.aceptar(propuesta.getIdPropuesta());
        assertThat(propuestas.findById(propuesta.getIdPropuesta()).orElseThrow().getFechaRespuesta()).isEqualTo(fecha);
        assertThatThrownBy(() -> alquileres.rechazar(propuesta.getIdPropuesta())).isInstanceOf(ExcepcionOperacion.class);
        actuarComo(propietario);
        assertThatThrownBy(() -> alquileres.retirar(propuesta.getIdPropuesta())).isInstanceOf(ExcepcionOperacion.class);
        assertThatThrownBy(() -> alquileres.proponer(elegida.getIdCita(), inmueble.getVersion(), acuerdoDePrueba())).isInstanceOf(ExcepcionOperacion.class);
    }

    @Test
    void anuncioRechazadoOCuentaInactivaImpidenElCierre() {
        PropuestaAlquiler propuesta = proponer();
        inmueble.setSelloVerificacion("RECHAZADO");
        inmueble = inmuebles.saveAndFlush(inmueble);
        actuarComo(inquilino);
        assertThatThrownBy(() -> alquileres.aceptar(propuesta.getIdPropuesta())).isInstanceOf(ExcepcionOperacion.class);
        inmueble.setSelloVerificacion("PROPIETARIO VERIFICADO");
        inmuebles.saveAndFlush(inmueble);
        propietario.setEstadoCuenta("INACTIVO");
        usuarios.saveAndFlush(propietario);
        assertThatThrownBy(() -> alquileres.aceptar(propuesta.getIdPropuesta())).isInstanceOf(ExcepcionOperacion.class);
        assertThat(propuestas.findById(propuesta.getIdPropuesta()).orElseThrow().isPendiente()).isTrue();
    }

    @Test
    void agendaDesactualizadaNoEnviaCondicionesQueElDuenoNoReviso() {
        Long versionAnterior = inmueble.getVersion();
        inmueble.setPrecioMensualSoles(new BigDecimal("1200.00"));
        inmueble = inmuebles.saveAndFlush(inmueble);
        actuarComo(propietario);
        assertThatThrownBy(() -> alquileres.proponer(elegida.getIdCita(), versionAnterior, acuerdoDePrueba())).isInstanceOf(ExcepcionOperacion.class);
        assertThat(propuestas.count()).isZero();
    }

    private PropuestaAlquiler proponer() {
        actuarComo(propietario);
        return alquileres.proponer(elegida.getIdCita(), inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getVersion(), acuerdoDePrueba());
    }

    private PropuestaAlquiler propuestaAnteriorALaRegla() {
        var propuesta = proponer();
        elegida.setInicioVisita(CalendarioVisitas.ahora().plusDays(1));
        elegida = citas.saveAndFlush(elegida);
        return propuesta;
    }

    private CitaVisita reservar(Usuario persona, Inmueble propiedad, int semana) {
        actuarComo(persona);
        OffsetDateTime turno = CalendarioVisitas.ahora().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
                .withHour(10).withMinute(30).withSecond(0).withNano(0).plusWeeks(semana);
        return visitas.reservar(new DatosReserva(propiedad.getIdInmueble(), "999111222", turno.toString(),
                "No", "No", 0, "No", 0));
    }
}
