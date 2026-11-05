package pe.utp.myhome;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.visitas.DatosReserva;
import pe.utp.myhome.visitas.ServicioVisitas;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VisitasProtegidasTest extends PruebasBackendBase {
    private static final String TURNO = "Sábado 10:30 AM - 11:15 AM";
    @Autowired ServicioVisitas servicio;

    private DatosReserva datos(Inmueble inmueble) {
        return new DatosReserva(inmueble.getIdInmueble(), "900000001", TURNO, "No", "No", null, "No", null);
    }

    private pe.utp.myhome.visitas.CitaVisita reservar(Usuario inquilino, Inmueble inmueble) {
        actuarComo(inquilino);
        return servicio.reservar(datos(inmueble));
    }

    @Test
    void inquilinosHomonimosNoCompartenVisitas() {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var primero = cuenta("Nombre compartido", "INQUILINO");
        var segundo = cuenta("Nombre compartido", "INQUILINO");
        var inmueble = propiedad(propietario);
        reservar(primero, inmueble);
        actuarComo(segundo);
        assertThat(servicio.listarPropias()).isEmpty();
    }

    @Test
    void propietarioSoloVeContactosDeSusInmuebles() {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var ajeno = cuenta("Otro propietario", "PROPIETARIO");
        var inquilino = cuenta("Inquilino", "INQUILINO");
        var inmueble = propiedad(propietario);
        reservar(inquilino, inmueble);
        actuarComo(ajeno);
        assertThat(servicio.listarAgenda()).isEmpty();
        actuarComo(propietario);
        assertThat(servicio.listarAgenda()).hasSize(1);
    }

    @Test
    void inquilinoNoPuedeCancelarLaVisitaAjena() {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var primero = cuenta("Primer inquilino", "INQUILINO");
        var segundo = cuenta("Segundo inquilino", "INQUILINO");
        var cita = reservar(primero, propiedad(propietario));
        actuarComo(segundo);
        assertThatThrownBy(() -> servicio.cancelar(cita.getIdCita())).isInstanceOf(ExcepcionOperacion.class);
        assertThat(citas.findById(cita.getIdCita()).orElseThrow().getEstadoCita()).isEqualTo("CONFIRMADA SIN CRUCE");
    }

    @Test
    void cancelarConservaHistorialYLiberaTurno() {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var primero = cuenta("Primer inquilino", "INQUILINO");
        var segundo = cuenta("Segundo inquilino", "INQUILINO");
        var inmueble = propiedad(propietario);
        var cita = reservar(primero, inmueble);
        servicio.cancelar(cita.getIdCita());
        servicio.cancelar(cita.getIdCita());
        var cancelada = citas.findById(cita.getIdCita()).orElseThrow();
        assertThat(cancelada.getEstadoCita()).isEqualTo("CANCELADA");
        assertThat(cancelada.getIdCancelador()).isEqualTo(primero.getIdUsuario());
        assertThat(cancelada.getFechaCancelacion()).isNotNull();
        var nueva = reservar(segundo, inmueble);
        assertThat(nueva.getIdCita()).isNotEqualTo(cita.getIdCita());
        assertThat(citas.count()).isEqualTo(2);
    }

    @Test
    void dobleEnvioDeUnUsuarioNoDuplicaLaCita() {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var inquilino = cuenta("Inquilino", "INQUILINO");
        var inmueble = propiedad(propietario);
        var primera = reservar(inquilino, inmueble);
        var segunda = servicio.reservar(datos(inmueble));
        assertThat(segunda.getIdCita()).isEqualTo(primera.getIdCita());
        assertThat(citas.count()).isEqualTo(1);
    }

    @Test
    void textoArbitrarioNoSeAceptaComoTurno() {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var inquilino = cuenta("Inquilino", "INQUILINO");
        var inmueble = propiedad(propietario);
        actuarComo(inquilino);
        assertThatThrownBy(() -> servicio.reservar(new DatosReserva(inmueble.getIdInmueble(), "900000001",
                "FECHA INVALIDA", null, null, null, null, null))).isInstanceOf(ExcepcionOperacion.class);
        assertThat(citas.count()).isZero();
    }

    @Test
    void noSeReservaUnInmuebleInexistente() {
        var inquilino = cuenta("Inquilino", "INQUILINO");
        actuarComo(inquilino);
        assertThatThrownBy(() -> servicio.reservar(new DatosReserva(999999L, "900000001", TURNO,
                null, null, null, null, null))).isInstanceOf(ExcepcionOperacion.class);
        assertThat(citas.count()).isZero();
    }

    @Test
    void identidadYTituloDeLaVisitaSeObtienenDelServidor() throws Exception {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var inquilino = cuenta("Identidad real", "INQUILINO");
        var inmueble = propiedad(propietario);
        navegador.perform(post("/visitas/agendar").with(como(inquilino)).header("Origin", "http://localhost")
                .param("idInmueble", inmueble.getIdInmueble().toString()).param("telefonoInquilino", "900000001")
                .param("fechaHoraVisita", TURNO).param("nombreInquilino", "Suplantación")
                .param("dniInquilino", "11111111").param("tituloInmueble", "Título falso"))
                .andExpect(status().is3xxRedirection());
        var cita = citas.findAll().get(0);
        assertThat(cita.getIdInquilino()).isEqualTo(inquilino.getIdUsuario());
        assertThat(cita.getNombreInquilino()).isEqualTo(inquilino.getNombreCompleto());
        assertThat(cita.getDniInquilino()).isEqualTo(inquilino.getDni());
        assertThat(cita.getTituloInmueble()).isEqualTo(inmueble.getTitulo());
    }

    @Test
    void seisSolicitudesConcurrentesDejanUnaSolaReservaActiva() throws Exception {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var inmueble = propiedad(propietario);
        List<Usuario> interesados = new ArrayList<>();
        for (int indice = 0; indice < 6; indice++) { interesados.add(cuenta("Inquilino concurrente", "INQUILINO")); }
        var barrera = new CyclicBarrier(6);
        var ejecutor = Executors.newFixedThreadPool(6);
        try {
            List<Callable<Boolean>> tareas = interesados.stream().<Callable<Boolean>>map(interesado -> () -> {
                actuarComo(interesado);
                try {
                    barrera.await(10, TimeUnit.SECONDS);
                    servicio.reservar(datos(inmueble));
                    return true;
                } catch (ExcepcionOperacion excepcion) {
                    assertThat(excepcion.getEstado().value()).isEqualTo(409);
                    return false;
                } finally { SecurityContextHolder.clearContext(); }
            }).toList();
            int confirmaciones = 0;
            for (var futuro : ejecutor.invokeAll(tareas, 20, TimeUnit.SECONDS)) {
                if (futuro.get(1, TimeUnit.SECONDS)) { confirmaciones++; }
            }
            assertThat(confirmaciones).isEqualTo(1);
            assertThat(citas.count()).isEqualTo(1);
        } finally { ejecutor.shutdownNow(); }
    }

    @Test
    void rechazarInmuebleNoEliminaSusVisitas() throws Exception {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var administrador = cuenta("Administrador", "ADMIN");
        var inquilino = cuenta("Inquilino", "INQUILINO");
        var inmueble = propiedad(propietario);
        reservar(inquilino, inmueble);
        navegador.perform(post("/admin/rechazar").with(como(administrador)).header("Origin", "http://localhost")
                .param("idInmueble", inmueble.getIdInmueble().toString()))
                .andExpect(status().is3xxRedirection());
        assertThat(citas.count()).isEqualTo(1);
        assertThat(inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getSelloVerificacion()).isEqualTo("RECHAZADO");
    }
}
