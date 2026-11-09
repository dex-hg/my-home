package pe.utp.myhome;

import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.DatosPublicacion;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.notificaciones.Notificacion;
import pe.utp.myhome.notificaciones.ServicioNotificaciones;
import pe.utp.myhome.notificaciones.TipoNotificacion;
import pe.utp.myhome.visitas.CalendarioVisitas;
import pe.utp.myhome.visitas.CitaVisita;
import pe.utp.myhome.visitas.DatosReserva;
import pe.utp.myhome.visitas.ServicioVisitas;
import static org.assertj.core.api.Assertions.*;

class AvisosActividadTest extends PruebasBackendBase {
    @Autowired private ServicioInmuebles publicaciones;
    @Autowired private ServicioVisitas visitas;
    @Autowired private ServicioNotificaciones avisos;
    @Autowired private PlatformTransactionManager transacciones;
    private Usuario propietario;
    private Usuario visitante;
    private Usuario administrador;
    private Inmueble inmueble;

    @BeforeEach
    void prepararActividad() {
        propietario = cuenta("Propietario de actividad", "PROPIETARIO");
        visitante = cuenta("Visitante de actividad", "INQUILINO");
        administrador = cuenta("Revisor de actividad", "ADMIN");
        inmueble = propiedad(propietario);
    }

    @Test
    void reservarAvisaSoloAlPropietarioConHorarioYNoDuplicaEnElReintento() {
        CitaVisita cita = reservar(0);
        assertThat(visitas.reservar(datos(0)).getIdCita()).isEqualTo(cita.getIdCita());
        assertThat(avisos.contarSinLeer()).isZero();
        actuarComo(propietario);
        Notificacion aviso = unico(TipoNotificacion.VISITA_RESERVADA);
        assertThat(aviso.getIdReferencia()).isEqualTo(cita.getIdCita());
        assertThat(aviso.getContenido()).contains(visitante.getNombreCompleto(), cita.getHorarioVisible(), inmueble.getTitulo());
        assertThat(aviso.getDestino()).isEqualTo("/?vista=agenda#visita-" + cita.getIdCita());
        avisos.marcarLeida(aviso.getIdNotificacion());
        reservar(0);
        actuarComo(propietario);
        assertThat(avisos.contarSinLeer()).isZero();
        assertThat(notificaciones.count()).isEqualTo(1);
    }

    @Test
    void cancelacionDelVisitanteAvisaAlDuenoSinDuplicarNiReabrirAvisosLeidos() {
        CitaVisita cita = reservar(0);
        visitas.cancelar(cita.getIdCita());
        actuarComo(propietario);
        Notificacion cancelacion = unico(TipoNotificacion.VISITA_CANCELADA_AL_PROPIETARIO);
        assertThat(cancelacion.getContenido()).contains("El visitante", cita.getHorarioVisible());
        avisos.marcarTodasLeidas();
        actuarComo(visitante);
        visitas.cancelar(cita.getIdCita());
        assertThat(avisos.listar(1, false)).isEmpty();
        actuarComo(propietario);
        assertThat(avisos.contarSinLeer()).isZero();
        assertThat(notificaciones.count()).isEqualTo(2);
    }

    @Test
    void cancelacionDelPropietarioAvisaSoloAlVisitante() {
        CitaVisita cita = reservar(0);
        actuarComo(propietario);
        visitas.cancelar(cita.getIdCita());
        assertThat(avisos.listar(1, false).getContent()).extracting(Notificacion::getTipo).containsExactly(TipoNotificacion.VISITA_RESERVADA);
        actuarComo(visitante);
        Notificacion cancelacion = unico(TipoNotificacion.VISITA_CANCELADA_AL_VISITANTE);
        assertThat(cancelacion.getContenido()).contains("El propietario");
        assertThat(cancelacion.getDestino()).isEqualTo("/?vista=miscitas#visita-" + cita.getIdCita());
    }

    @Test
    void cancelacionAdministrativaAvisaAAmbasPartesYSoloUnaVez() {
        CitaVisita cita = reservar(0);
        actuarComo(administrador);
        visitas.cancelar(cita.getIdCita());
        visitas.cancelar(cita.getIdCita());
        assertThat(avisos.listar(1, false)).isEmpty();
        actuarComo(propietario);
        assertThat(unico(TipoNotificacion.VISITA_CANCELADA_AL_PROPIETARIO).getContenido()).contains("Administración");
        actuarComo(visitante);
        assertThat(unico(TipoNotificacion.VISITA_CANCELADA_AL_VISITANTE).getContenido()).contains("Administración");
        assertThat(notificaciones.count()).isEqualTo(3);
    }

    @Test
    void rechazoAvisaAlDuenoYACadaVisitaFuturaSinDivulgarElMotivoPrivado() {
        CitaVisita futura = reservar(0);
        CitaVisita anterior = reservar(1);
        anterior.setInicioVisita(CalendarioVisitas.ahora().minusDays(7));
        citas.saveAndFlush(anterior);
        String motivo = "Observación privada " + "x".repeat(480);
        actuarComo(administrador);
        publicaciones.rechazar(inmueble.getIdInmueble(), motivo);
        publicaciones.rechazar(inmueble.getIdInmueble(), motivo);
        actuarComo(propietario);
        Notificacion decision = unico(TipoNotificacion.ANUNCIO_RECHAZADO);
        assertThat(decision.getIdInmueble()).isEqualTo(inmueble.getIdInmueble());
        assertThat(decision.getDestino()).isEqualTo("/?vista=historial-anuncio&inmueble=" + inmueble.getIdInmueble()
                + "#evento-" + decision.getIdReferencia());
        assertThat(movimientos.findById(decision.getIdReferencia()).orElseThrow().getObservacion()).isEqualTo(motivo);
        actuarComo(visitante);
        assertThat(avisos.listar(1, false).getContent()).hasSize(1);
        Notificacion cancelacion = unico(TipoNotificacion.VISITA_CANCELADA_POR_RECHAZO);
        assertThat(cancelacion.getIdReferencia()).isEqualTo(futura.getIdCita());
        assertThat(cancelacion.getContenido()).doesNotContain(motivo, "Observación privada");
        assertThat(citas.findById(anterior.getIdCita()).orElseThrow().getEstadoCita()).isEqualTo(CitaVisita.CONFIRMADA);
    }

    @Test
    void cadaNuevaDecisionUsaSuEventoYConservaElAvisoAnteriorLeido() {
        actuarComo(administrador);
        publicaciones.rechazar(inmueble.getIdInmueble(), "Primer motivo privado");
        actuarComo(propietario);
        Notificacion primera = unico(TipoNotificacion.ANUNCIO_RECHAZADO);
        avisos.marcarLeida(primera.getIdNotificacion());
        Inmueble actual = inmuebles.findById(inmueble.getIdInmueble()).orElseThrow();
        publicaciones.reenviar(actual.getIdInmueble(), actual.getVersion(), DatosPublicacion.desde(actual));
        actuarComo(administrador);
        publicaciones.rechazar(inmueble.getIdInmueble(), "Segundo motivo privado");
        actuarComo(propietario);
        var decisiones = avisos.listar(1, false).getContent();
        assertThat(decisiones).hasSize(2);
        assertThat(decisiones.getFirst().getIdReferencia()).isNotEqualTo(primera.getIdReferencia());
        assertThat(decisiones.getLast().isLeida()).isTrue();
        assertThat(avisos.contarSinLeer()).isEqualTo(1);
    }

    @Test
    void aprobacionNoSeConfundeConDisponibilidadNiAvisaAlAdministrador() {
        inmueble.marcarAlquilado();
        inmueble.setSelloVerificacion("PENDIENTE DE VALIDACIÓN");
        inmuebles.saveAndFlush(inmueble);
        actuarComo(administrador);
        publicaciones.aprobar(inmueble.getIdInmueble(), null);
        publicaciones.aprobar(inmueble.getIdInmueble(), null);
        publicaciones.aprobar(inmueble.getIdInmueble(), "APROBADO");
        assertThat(avisos.contarSinLeer()).isZero();
        actuarComo(propietario);
        assertThat(unico(TipoNotificacion.ANUNCIO_APROBADO).getContenido()).doesNotContain("puede recibir visitas");
        assertThat(notificaciones.count()).isEqualTo(1);
    }

    @Test
    void fallosDeTransaccionReviertenReservasCancelacionesDecisionesYAvisos() {
        actuarComo(visitante);
        var transaccion = new TransactionTemplate(transacciones);
        assertThatThrownBy(() -> transaccion.executeWithoutResult(estado -> {
            visitas.reservar(datos(0));
            throw new IllegalStateException("Fallo controlado");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(citas.count()).isZero();
        assertThat(notificaciones.count()).isZero();
        CitaVisita cita = reservar(0);
        assertThatThrownBy(() -> transaccion.executeWithoutResult(estado -> {
            visitas.cancelar(cita.getIdCita());
            throw new IllegalStateException("Fallo controlado");
        })).isInstanceOf(IllegalStateException.class);
        actuarComo(administrador);
        assertThatThrownBy(() -> transaccion.executeWithoutResult(estado -> {
            publicaciones.rechazar(inmueble.getIdInmueble(), "Motivo privado");
            throw new IllegalStateException("Fallo controlado");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(citas.findById(cita.getIdCita()).orElseThrow().getEstadoCita()).isEqualTo(CitaVisita.CONFIRMADA);
        assertThat(movimientos.count()).isZero();
        assertThat(notificaciones.count()).isEqualTo(1);
    }

    @Test
    void operacionesSinPermisoNoGeneranAvisos() {
        CitaVisita cita = reservar(0);
        actuarComo(cuenta("Cuenta ajena", "INQUILINO"));
        assertThatThrownBy(() -> visitas.cancelar(cita.getIdCita())).isInstanceOf(ExcepcionOperacion.class);
        assertThatThrownBy(() -> publicaciones.rechazar(inmueble.getIdInmueble(), "Motivo ajeno")).isInstanceOf(ExcepcionOperacion.class);
        assertThat(notificaciones.count()).isEqualTo(1);
    }

    private Notificacion unico(TipoNotificacion tipo) {
        var coincidencias = avisos.listar(1, false).getContent().stream().filter(aviso -> aviso.getTipo() == tipo).toList();
        assertThat(coincidencias).hasSize(1);
        return coincidencias.getFirst();
    }

    private CitaVisita reservar(int semana) {
        actuarComo(visitante);
        return visitas.reservar(datos(semana));
    }

    private DatosReserva datos(int semana) {
        String turno = CalendarioVisitas.ahora().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
                .withHour(10).withMinute(30).withSecond(0).withNano(0).plusWeeks(semana).toString();
        return new DatosReserva(inmueble.getIdInmueble(), "999111222", turno, "No", "No", 0, "No", 0);
    }
}
