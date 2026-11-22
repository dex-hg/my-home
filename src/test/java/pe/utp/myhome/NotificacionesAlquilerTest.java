package pe.utp.myhome;

import java.time.DayOfWeek;
import java.time.OffsetDateTime;
import java.time.temporal.TemporalAdjusters;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pe.utp.myhome.alquileres.PropuestaAlquiler;
import pe.utp.myhome.alquileres.ServicioAlquileres;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.notificaciones.ServicioNotificaciones;
import pe.utp.myhome.notificaciones.TipoNotificacion;
import pe.utp.myhome.visitas.CalendarioVisitas;
import pe.utp.myhome.visitas.CitaVisita;
import pe.utp.myhome.visitas.DatosReserva;
import pe.utp.myhome.visitas.ServicioVisitas;
import static org.assertj.core.api.Assertions.*;

class NotificacionesAlquilerTest extends PruebasBackendBase {
    @Autowired private ServicioNotificaciones servicio;
    @Autowired private ServicioAlquileres alquileres;
    @Autowired private ServicioVisitas visitas;
    @Autowired private PlatformTransactionManager transacciones;
    private Usuario propietario;
    private Usuario inquilino;
    private Usuario otro;
    private Inmueble inmueble;
    private CitaVisita elegida;

    @BeforeEach
    void prepararNotificaciones() {
        propietario = cuenta("Propietario de avisos", "PROPIETARIO");
        inquilino = cuenta("Inquilino de avisos", "INQUILINO");
        otro = cuenta("Otro visitante", "INQUILINO");
        inmueble = propiedad(propietario);
        actuarComo(inquilino);
        elegida = iniciarVisita(visitas.reservar(datos(0)));
        notificaciones.deleteAll(); // Esta clase aísla los avisos de las propuestas de alquiler.
    }

    @Test
    void nuevaPropuestaSoloAvisaAlDestinatarioYElReenvioNoDuplicaNiReabreLectura() {
        var propuesta = proponer();
        assertThat(notificaciones.count()).isEqualTo(1);
        assertThat(servicio.contarSinLeer()).isZero();
        actuarComo(inquilino);
        var aviso = servicio.listar(1, true).getContent().getFirst();
        assertThat(aviso.getIdReferencia()).isEqualTo(propuesta.getIdPropuesta());
        assertThat(aviso.getTipo()).isEqualTo(TipoNotificacion.PROPUESTA_RECIBIDA);
        assertThat(aviso.getContenido()).contains(inmueble.getTitulo(), propietario.getNombreCompleto());
        servicio.marcarLeida(aviso.getIdNotificacion());
        assertThat(proponer().getIdPropuesta()).isEqualTo(propuesta.getIdPropuesta());
        actuarComo(inquilino);
        assertThat(servicio.contarSinLeer()).isZero();
        assertThat(notificaciones.count()).isEqualTo(1);
        actuarComo(otro);
        assertThat(servicio.listar(1, false)).isEmpty();
    }

    @Test
    void aceptarNotificaAlDuenoYAAfectadosYAtiendeElAvisoRecibido() {
        actuarComo(otro);
        CitaVisita cancelable = visitas.reservar(datos(1));
        var propuesta = proponer();
        actuarComo(inquilino);
        alquileres.aceptar(propuesta.getIdPropuesta());
        alquileres.aceptar(propuesta.getIdPropuesta());
        assertThat(servicio.contarSinLeer()).isZero();
        actuarComo(propietario);
        var respuesta = servicio.listar(1, true).getContent().getFirst();
        assertThat(respuesta.getTipo()).isEqualTo(TipoNotificacion.PROPUESTA_ACEPTADA);
        assertThat(respuesta.getDestino()).isEqualTo("/?vista=agenda#propuesta-" + propuesta.getIdPropuesta());
        actuarComo(otro);
        var cancelacion = servicio.listar(1, true).getContent().getFirst();
        assertThat(cancelacion.getTipo()).isEqualTo(TipoNotificacion.VISITA_CANCELADA_POR_ALQUILER);
        assertThat(cancelacion.getIdReferencia()).isEqualTo(cancelable.getIdCita());
        assertThat(notificaciones.count()).isEqualTo(4); // Incluye la reserva del segundo visitante.
    }

    @Test
    void rechazarYRetirarAvisanALaContraparteSinDuplicarRespuestas() {
        var primera = proponer();
        actuarComo(inquilino);
        alquileres.rechazar(primera.getIdPropuesta());
        alquileres.rechazar(primera.getIdPropuesta());
        assertThat(servicio.contarSinLeer()).isZero();
        actuarComo(propietario);
        assertThat(servicio.listar(1, true).getContent()).extracting(aviso -> aviso.getTipo())
                .containsExactly(TipoNotificacion.PROPUESTA_RECHAZADA);
        var segunda = proponer();
        alquileres.retirar(segunda.getIdPropuesta());
        alquileres.retirar(segunda.getIdPropuesta());
        actuarComo(inquilino);
        assertThat(servicio.listar(1, true).getContent()).extracting(aviso -> aviso.getTipo())
                .containsExactly(TipoNotificacion.PROPUESTA_RETIRADA, TipoNotificacion.PROPUESTA_RECIBIDA);
        assertThat(notificaciones.count()).isEqualTo(4);
    }

    @Test
    void leerUnaOTodasSoloAfectaALaCuentaActualYNoCambiaLaPropuesta() {
        var propuesta = proponer();
        Long identificador = notificaciones.findAll().getFirst().getIdNotificacion();
        assertThatThrownBy(() -> servicio.abrir(identificador)).isInstanceOf(ExcepcionOperacion.class);
        servicio.marcarTodasLeidas();
        assertThat(notificaciones.findById(identificador).orElseThrow().isLeida()).isFalse();
        actuarComo(inquilino);
        assertThat(servicio.abrir(identificador)).isEqualTo("/?vista=miscitas#propuesta-" + propuesta.getIdPropuesta());
        OffsetDateTime primeraLectura = notificaciones.findById(identificador).orElseThrow().getFechaLectura();
        servicio.abrir(identificador);
        servicio.marcarLeida(identificador);
        servicio.marcarTodasLeidas();
        assertThat(notificaciones.findById(identificador).orElseThrow().getFechaLectura()).isEqualTo(primeraLectura);
        assertThat(propuestas.findById(propuesta.getIdPropuesta()).orElseThrow().isPendiente()).isTrue();
    }

    @Test
    void bandejaPaginaFiltraYRecuperaLaUltimaPaginaCuandoQuedaVacia() {
        for (int indice = 0; indice < 12; indice++) {
            var propuesta = proponer();
            alquileres.retirar(propuesta.getIdPropuesta());
        }
        actuarComo(inquilino);
        var primera = servicio.listar(1, false);
        var segunda = servicio.listar(2, false);
        assertThat(primera.getTotalElements()).isEqualTo(24);
        assertThat(primera.getContent()).hasSize(20);
        assertThat(segunda.getContent()).hasSize(4);
        assertThat(primera.getContent()).extracting(aviso -> aviso.getIdNotificacion())
                .doesNotContainAnyElementsOf(segunda.getContent().stream().map(aviso -> aviso.getIdNotificacion()).toList());
        assertThat(servicio.listar(500, false).getNumber()).isEqualTo(1);
        servicio.marcarTodasLeidas();
        assertThat(servicio.listar(2, true).getNumber()).isZero();
        assertThat(servicio.listar(1, true)).isEmpty();
        assertThat(servicio.listar(1, false).getTotalElements()).isEqualTo(24);
    }

    @Test
    void unaTransaccionFallidaNoDejaPropuestasNiAvisosHuerfanos() {
        actuarComo(propietario);
        assertThatThrownBy(() -> new TransactionTemplate(transacciones).executeWithoutResult(estado -> {
            alquileres.proponer(elegida.getIdCita(), inmueble.getVersion(), acuerdoDePrueba());
            throw new IllegalStateException("Fallo controlado antes de confirmar la transacción.");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(propuestas.count()).isZero();
        assertThat(notificaciones.count()).isZero();
        assertThat(inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().estaDisponible()).isTrue();
    }

    @Test
    void rechazoAdministrativoNoCreaUnAvisoDeAlquilerConfirmado() {
        var propuesta = proponer();
        inmueble.setSelloVerificacion("RECHAZADO");
        inmuebles.saveAndFlush(inmueble);
        actuarComo(inquilino);
        assertThatThrownBy(() -> alquileres.aceptar(propuesta.getIdPropuesta())).isInstanceOf(ExcepcionOperacion.class);
        assertThat(notificaciones.count()).isEqualTo(1);
        assertThat(servicio.contarSinLeer()).isEqualTo(1);
    }

    @Test
    void entradasInvalidasYCuentaInactivaNoPermitenLeerAvisos() {
        proponer();
        actuarComo(inquilino);
        assertThatThrownBy(() -> servicio.listar(0, false)).isInstanceOf(ExcepcionOperacion.class);
        assertThatThrownBy(() -> servicio.marcarLeida(-1L)).isInstanceOf(ExcepcionOperacion.class);
        inquilino.setEstadoCuenta("INACTIVO");
        usuarios.saveAndFlush(inquilino);
        assertThatThrownBy(() -> servicio.listar(1, false)).isInstanceOf(ExcepcionOperacion.class);
        assertThatThrownBy(servicio::marcarTodasLeidas).isInstanceOf(ExcepcionOperacion.class);
    }

    private PropuestaAlquiler proponer() {
        actuarComo(propietario);
        return alquileres.proponer(elegida.getIdCita(), inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getVersion(), acuerdoDePrueba());
    }

    private DatosReserva datos(int semana) {
        String turno = CalendarioVisitas.ahora().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
                .withHour(10).withMinute(30).withSecond(0).withNano(0).plusWeeks(semana).toString();
        return new DatosReserva(inmueble.getIdInmueble(), "999111222", turno, "No", "No", 0, "No", 0);
    }
}
