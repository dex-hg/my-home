package pe.utp.myhome;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.DatosPublicacion;
import pe.utp.myhome.inmuebles.EventoAnuncio;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.visitas.CalendarioVisitas;
import pe.utp.myhome.visitas.CitaVisita;
import pe.utp.myhome.visitas.DatosReserva;
import pe.utp.myhome.visitas.ServicioVisitas;
import static org.assertj.core.api.Assertions.*;

class CorreccionAnunciosTest extends PruebasBackendBase {
    @Autowired private ServicioInmuebles servicio;
    @Autowired private ServicioVisitas visitas;
    private Usuario propietario;
    private Usuario administrador;
    private Usuario visitante;
    private Inmueble inmueble;

    @BeforeEach
    void prepararCorreccion() {
        propietario = cuenta("Propietario de correcciones", "PROPIETARIO");
        administrador = cuenta("Revisor de correcciones", "ADMIN");
        visitante = cuenta("Visitante de correcciones", "INQUILINO");
        inmueble = propiedad(propietario);
    }

    @Test
    void corrigeElMismoAnuncioConservaMotivoEnHistorialYNoReactivaVisitas() {
        actuarComo(visitante);
        var turno = CalendarioVisitas.ahora().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
                .withHour(10).withMinute(30).withSecond(0).withNano(0);
        var cita = visitas.reservar(new DatosReserva(inmueble.getIdInmueble(), "999111222", turno.toString(),
                "No", "No", 0, "No", 0));
        rechazar();
        Long version = actual().getVersion();
        actuarComo(propietario);
        servicio.reenviar(inmueble.getIdInmueble(), version, datosCorregidos());
        Inmueble corregido = actual();
        assertThat(inmuebles.count()).isEqualTo(1);
        assertThat(corregido.getIdPropietario()).isEqualTo(propietario.getIdUsuario());
        assertThat(corregido.getTitulo()).isEqualTo("Departamento corregido para revisión");
        assertThat(corregido.getPrecioMensualSoles()).isEqualByComparingTo("1350.00");
        assertThat(corregido.getSelloVerificacion()).isEqualTo("PENDIENTE DE VALIDACIÓN");
        assertThat(corregido.getMotivoRechazo()).isNull();
        assertThat(corregido.getIdRevisor()).isNull();
        assertThat(corregido.getFechaRevision()).isNull();
        assertThat(ServicioInmuebles.habilitadoParaVisitas(corregido)).isFalse();
        assertThat(citas.findById(cita.getIdCita()).orElseThrow().getEstadoCita()).isEqualTo(CitaVisita.CANCELADA);
        var historial = servicio.consultarHistorial(inmueble.getIdInmueble());
        assertThat(historial.eventos()).extracting(EventoAnuncio::getAccion).containsExactly("REENVIADO", "RECHAZADO");
        assertThat(historial.eventos().get(1).getObservacion()).isEqualTo("El código no corresponde al inmueble.");
        actuarComo(administrador);
        servicio.aprobar(inmueble.getIdInmueble(), null, corregido.getVersion());
        assertThat(ServicioInmuebles.habilitadoParaVisitas(actual())).isTrue();
        assertThat(servicio.consultarHistorial(inmueble.getIdInmueble()).eventos())
                .extracting(EventoAnuncio::getAccion).containsExactly("APROBADO", "REENVIADO", "RECHAZADO");
        assertThat(citas.findById(cita.getIdCita()).orElseThrow().getEstadoCita()).isEqualTo(CitaVisita.CANCELADA);
    }

    @Test
    void soloElPropietarioPuedeCorregirYConsultarSuHistorial() {
        rechazar();
        for (Usuario ajeno : List.of(cuenta("Otro propietario", "PROPIETARIO"), visitante)) {
            actuarComo(ajeno);
            assertThatThrownBy(() -> servicio.cargarParaCorregir(inmueble.getIdInmueble())).isInstanceOf(ExcepcionOperacion.class);
            assertThatThrownBy(() -> servicio.reenviar(inmueble.getIdInmueble(), actual().getVersion(), datosCorregidos()))
                    .isInstanceOf(ExcepcionOperacion.class);
            assertThatThrownBy(() -> servicio.consultarHistorial(inmueble.getIdInmueble())).isInstanceOf(ExcepcionOperacion.class);
        }
        actuarComo(administrador);
        assertThat(servicio.consultarHistorial(inmueble.getIdInmueble()).eventos()).hasSize(1);
        assertThatThrownBy(() -> servicio.cargarParaCorregir(inmueble.getIdInmueble())).isInstanceOf(ExcepcionOperacion.class);
    }

    @Test
    void validacionesInvalidasReviertenLosCambiosYNoCreanMovimientos() {
        rechazar();
        actuarComo(propietario);
        for (String precio : List.of("-1", "1.001", "100000000.00")) {
            Inmueble borrador = actual();
            borrador.setPrecioMensualSoles(new BigDecimal(precio));
            assertThatThrownBy(() -> servicio.reenviar(inmueble.getIdInmueble(), actual().getVersion(), DatosPublicacion.desde(borrador)))
                    .isInstanceOf(ExcepcionOperacion.class);
        }
        Inmueble borrador = actual();
        borrador.setCantidadMaxMascotas(0);
        assertThatThrownBy(() -> servicio.reenviar(inmueble.getIdInmueble(), actual().getVersion(), DatosPublicacion.desde(borrador)))
                .isInstanceOf(ExcepcionOperacion.class);
        assertThat(actual().getPrecioMensualSoles()).isEqualByComparingTo("1000.00");
        assertThat(actual().getMotivoRechazo()).isEqualTo("El código no corresponde al inmueble.");
        assertThat(movimientos.count()).isEqualTo(1);
    }

    @Test
    void rechazaVersionAntiguaYEstadosQueNoPermitenCorreccion() {
        actuarComo(propietario);
        assertThatThrownBy(() -> servicio.reenviar(inmueble.getIdInmueble(), inmueble.getVersion(), datosCorregidos()))
                .isInstanceOf(ExcepcionOperacion.class);
        rechazar();
        actuarComo(propietario);
        for (Long version : new Long[]{null, -1L, inmueble.getVersion()}) {
            assertThatThrownBy(() -> servicio.reenviar(inmueble.getIdInmueble(), version, datosCorregidos()))
                    .isInstanceOf(ExcepcionOperacion.class);
        }
        Inmueble alquilado = actual();
        alquilado.marcarAlquilado();
        inmuebles.saveAndFlush(alquilado);
        assertThatThrownBy(() -> servicio.cargarParaCorregir(inmueble.getIdInmueble())).isInstanceOf(ExcepcionOperacion.class);
        assertThatThrownBy(() -> servicio.reenviar(inmueble.getIdInmueble(), actual().getVersion(), datosCorregidos()))
                .isInstanceOf(ExcepcionOperacion.class);
    }

    @Test
    void reenvioRepetidoYRevisionDesactualizadaNoDuplicanNiApruebanDatosNuevos() {
        rechazar();
        Long versionAnterior = actual().getVersion();
        actuarComo(propietario);
        servicio.reenviar(inmueble.getIdInmueble(), versionAnterior, datosCorregidos());
        assertThatThrownBy(() -> servicio.reenviar(inmueble.getIdInmueble(), versionAnterior, datosCorregidos()))
                .isInstanceOf(ExcepcionOperacion.class);
        actuarComo(administrador);
        assertThatThrownBy(() -> servicio.aprobar(inmueble.getIdInmueble(), null, versionAnterior)).isInstanceOf(ExcepcionOperacion.class);
        assertThatThrownBy(() -> servicio.rechazar(inmueble.getIdInmueble(), "Otro motivo", versionAnterior)).isInstanceOf(ExcepcionOperacion.class);
        assertThat(actual().getSelloVerificacion()).isEqualTo("PENDIENTE DE VALIDACIÓN");
        assertThat(movimientos.count()).isEqualTo(2);
    }

    @Test
    void cuentaInactivaNoRecuperaAccesoACorreccionOHistorial() {
        rechazar();
        actuarComo(propietario);
        propietario.setEstadoCuenta("SUSPENDIDO");
        usuarios.saveAndFlush(propietario);
        assertThatThrownBy(() -> servicio.cargarParaCorregir(inmueble.getIdInmueble())).isInstanceOf(ExcepcionOperacion.class);
        assertThatThrownBy(() -> servicio.consultarHistorial(inmueble.getIdInmueble())).isInstanceOf(ExcepcionOperacion.class);
    }

    @Test
    void dosReenviosSimultaneosSoloRegistranUnaCorreccion() throws Exception {
        rechazar();
        Long version = actual().getVersion();
        DatosPublicacion datos = datosCorregidos();
        var salida = new CountDownLatch(1);
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var tarea = (java.util.concurrent.Callable<Boolean>) () -> {
                actuarComo(propietario);
                try {
                    if (!salida.await(5, TimeUnit.SECONDS)) { throw new IllegalStateException("No se inició la prueba."); }
                    servicio.reenviar(inmueble.getIdInmueble(), version, datos);
                    return true;
                } catch (ExcepcionOperacion excepcion) {
                    assertThat(excepcion.getEstado().value()).isEqualTo(409);
                    return false;
                } finally { SecurityContextHolder.clearContext(); }
            };
            var primera = ejecutor.submit(tarea);
            var segunda = ejecutor.submit(tarea);
            salida.countDown();
            assertThat(List.of(primera.get(15, TimeUnit.SECONDS), segunda.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
        assertThat(movimientos.count()).isEqualTo(2);
    }

    private Inmueble actual() { return inmuebles.findById(inmueble.getIdInmueble()).orElseThrow(); }

    private void rechazar() {
        actuarComo(administrador);
        servicio.rechazar(inmueble.getIdInmueble(), "El código no corresponde al inmueble.");
    }

    private DatosPublicacion datosCorregidos() {
        Inmueble borrador = actual();
        borrador.setTitulo("Departamento corregido para revisión");
        borrador.setCodigoDocumento("CORREGIDO-FICTICIO");
        borrador.setPrecioMensualSoles(new BigDecimal("1350.00"));
        return DatosPublicacion.desde(borrador);
    }
}
