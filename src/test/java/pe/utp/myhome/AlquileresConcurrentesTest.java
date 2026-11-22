package pe.utp.myhome;

import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import pe.utp.myhome.alquileres.PropuestaAlquiler;
import pe.utp.myhome.alquileres.ServicioAlquileres;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.visitas.CalendarioVisitas;
import pe.utp.myhome.visitas.CitaVisita;
import pe.utp.myhome.visitas.DatosReserva;
import pe.utp.myhome.visitas.ServicioVisitas;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

class AlquileresConcurrentesTest extends PruebasBackendBase {
    @Autowired private ServicioAlquileres alquileres;
    @Autowired private ServicioVisitas visitas;
    private Usuario propietario;
    private Usuario inquilino;
    private Inmueble inmueble;
    private CitaVisita elegida;

    @BeforeEach
    void prepararAlquiler() {
        propietario = cuenta("Propietario", "PROPIETARIO");
        inquilino = cuenta("Inquilino", "INQUILINO");
        inmueble = propiedad(propietario);
        actuarComo(inquilino);
        elegida = iniciarVisita(visitas.reservar(datos(0)));
    }

    @Test
    void propuestasSimultaneasDejanUnaSolaPendiente() throws Exception {
        Usuario otro = cuenta("Otro inquilino", "INQUILINO");
        actuarComo(otro);
        CitaVisita segunda = iniciarVisita(visitas.reservar(datos(1)));
        List<Boolean> resultados = competir(
                comoCuenta(propietario, () -> alquileres.proponer(elegida.getIdCita(), inmueble.getVersion(), acuerdoDePrueba())),
                comoCuenta(propietario, () -> alquileres.proponer(segunda.getIdCita(), inmueble.getVersion(), acuerdoDePrueba())));
        assertThat(resultados).containsExactlyInAnyOrder(true, false);
        assertThat(propuestas.count()).isEqualTo(1);
        assertThat(propuestas.findAll().getFirst().isPendiente()).isTrue();
    }

    @Test
    void confirmarYRetirarSonDecisionesExcluyentes() throws Exception {
        actuarComo(propietario);
        var propuesta = alquileres.proponer(elegida.getIdCita(), inmueble.getVersion(), acuerdoDePrueba());
        assertThat(competir(comoCuenta(inquilino, () -> alquileres.aceptar(propuesta.getIdPropuesta())),
                comoCuenta(propietario, () -> alquileres.retirar(propuesta.getIdPropuesta()))))
                .containsExactlyInAnyOrder(true, false);
        PropuestaAlquiler resuelta = propuestas.findById(propuesta.getIdPropuesta()).orElseThrow();
        Inmueble guardado = inmuebles.findById(inmueble.getIdInmueble()).orElseThrow();
        assertThat(guardado.estaDisponible()).isEqualTo(PropuestaAlquiler.RETIRADA.equals(resuelta.getEstado()));
        assertThat(resuelta.getFechaRespuesta()).isNotNull();
    }

    @Test
    void reservarDuranteElCierreNoDejaUnaVisitaFuturaAjenaActiva() throws Exception {
        Usuario otro = cuenta("Otro inquilino", "INQUILINO");
        actuarComo(propietario);
        var propuesta = alquileres.proponer(elegida.getIdCita(), inmueble.getVersion(), acuerdoDePrueba());
        competir(comoCuenta(inquilino, () -> alquileres.aceptar(propuesta.getIdPropuesta())),
                comoCuenta(otro, () -> visitas.reservar(datos(1))));
        assertThat(propuestas.findById(propuesta.getIdPropuesta()).orElseThrow().isAceptada()).isTrue();
        assertThat(citas.findAll().stream().filter(cita -> otro.getIdUsuario().equals(cita.getIdInquilino()))
                .noneMatch(cita -> cita.estaActiva(CalendarioVisitas.ahora()))).isTrue();
    }

    @Test
    void dosAceptacionesSimultaneasMantienenUnSoloCierre() throws Exception {
        actuarComo(propietario);
        var propuesta = alquileres.proponer(elegida.getIdCita(), inmueble.getVersion(), acuerdoDePrueba());
        assertThat(competir(comoCuenta(inquilino, () -> alquileres.aceptar(propuesta.getIdPropuesta())),
                comoCuenta(inquilino, () -> alquileres.aceptar(propuesta.getIdPropuesta()))))
                .containsOnly(true);
        assertThat(propuestas.count()).isEqualTo(1);
        assertThat(propuestas.findById(propuesta.getIdPropuesta()).orElseThrow().isAceptada()).isTrue();
        assertThat(inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getEstadoDisponibilidad()).isEqualTo(Inmueble.ALQUILADO);
        assertThat(consultas.queryForObject("SELECT count(*) FROM alquileres WHERE estado='ACTIVO'", Integer.class)).isEqualTo(1);
    }

    @Test
    void reaperturasConcurrentesRegistranUnSoloMovimiento() throws Exception {
        actuarComo(propietario);
        var propuesta = alquileres.proponer(elegida.getIdCita(), inmueble.getVersion(), acuerdoDePrueba());
        actuarComo(inquilino);
        alquileres.aceptar(propuesta.getIdPropuesta());
        var cierre = navegador.perform(post("/alquileres/finalizar").with(como(propietario)).with(csrf())
                .param("idPropuesta", propuesta.getIdPropuesta().toString())).andReturn().getResponse();
        assertThat(cierre.getStatus()).isEqualTo(302);
        var version = inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getVersion().toString();
        Runnable reabrir = () -> reabrir(version);
        assertThat(competir(reabrir, reabrir)).containsExactlyInAnyOrder(true, false);
        assertThat(inmuebles.estaPublicado(inmueble.getIdInmueble())).isTrue();
        assertThat(consultas.queryForObject("SELECT count(*) FROM alquileres WHERE reabierto_en IS NOT NULL", Integer.class)).isEqualTo(1);
        assertThat(consultas.queryForObject("SELECT count(*) FROM historial_anuncios WHERE accion='REACTIVACION'", Integer.class))
                .isEqualTo(1);
    }

    private void reabrir(String version) {
        int estado;
        try {
            estado = navegador.perform(post("/inmuebles/vigencia").with(como(propietario)).with(csrf())
                    .param("idInmueble", inmueble.getIdInmueble().toString()).param("versionInmueble", version)
                    .param("operacion", "REACTIVAR").param("regreso", "publicar")).andReturn().getResponse().getStatus();
        } catch (Exception excepcion) {
            throw new IllegalStateException(excepcion);
        }
        if (estado == 409) { throw ExcepcionOperacion.conflicto("Reapertura ya registrada."); }
        assertThat(estado).isEqualTo(302);
    }

    private Runnable comoCuenta(Usuario usuario, Runnable accion) {
        return () -> {
            actuarComo(usuario);
            try { accion.run(); }
            finally { SecurityContextHolder.clearContext(); }
        };
    }

    private List<Boolean> competir(Runnable primera, Runnable segunda) throws Exception {
        var salida = new CountDownLatch(1);
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var uno = ejecutor.submit(tarea(primera, salida));
            var dos = ejecutor.submit(tarea(segunda, salida));
            salida.countDown();
            return List.of(uno.get(10, TimeUnit.SECONDS), dos.get(10, TimeUnit.SECONDS));
        }
    }

    private Callable<Boolean> tarea(Runnable accion, CountDownLatch salida) {
        return () -> {
            if (!salida.await(5, TimeUnit.SECONDS)) { throw new IllegalStateException("No comenzaron las solicitudes concurrentes."); }
            try { accion.run(); return true; }
            catch (ExcepcionOperacion excepcion) { return false; }
        };
    }

    private DatosReserva datos(int semana) {
        String turno = CalendarioVisitas.ahora().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
                .withHour(10).withMinute(30).withSecond(0).withNano(0).plusWeeks(semana).toString();
        return new DatosReserva(inmueble.getIdInmueble(), "999111222", turno, "No", "No", 0, "No", 0);
    }
}
