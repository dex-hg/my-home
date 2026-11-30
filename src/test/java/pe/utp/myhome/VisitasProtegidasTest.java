package pe.utp.myhome;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.OffsetDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.visitas.CalendarioVisitas;
import pe.utp.myhome.visitas.CitaVisita;
import pe.utp.myhome.visitas.DatosReserva;
import pe.utp.myhome.visitas.ServicioVisitas;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VisitasProtegidasTest extends PruebasBackendBase {
    private static final String TURNO = CalendarioVisitas.ahora().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
            .withHour(10).withMinute(30).withSecond(0).withNano(0).toString();
    @Autowired ServicioVisitas servicio;

    private DatosReserva datos(Inmueble inmueble) {
        return datos(inmueble, TURNO);
    }

    private DatosReserva datos(Inmueble inmueble, String turno) {
        return new DatosReserva(inmueble.getIdInmueble(), "900000001", turno, "No", null, 0, null, 0);
    }

    private CitaVisita reservar(Usuario inquilino, Inmueble inmueble) {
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
    void misVisitasMuestraLosDetallesDelAnuncioSoloAlVisitante() throws Exception {
        var titular = cuenta("Titular de la vivienda", "PROPIETARIO");
        var visitante = cuenta("Visitante", "INQUILINO");
        var anuncio = propiedad(titular);
        consultas.update("""
                UPDATE inmuebles SET tipo_vivienda = 'DEPARTAMENTO', banos = 1, agua_cobro = 'FIJO', agua_importe = 45.00
                WHERE id_inmueble = ?
                """, anuncio.getIdInmueble());
        var visita = reservar(visitante, anuncio);

        String propia = navegador.perform(get("/?vista=miscitas").with(como(visitante))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(propia).contains("visita-" + visita.getIdCita(), "Ver costos y datos del anuncio", titular.getNombreCompleto(),
                "Agua", "S/ 45.00", "Internet").doesNotContain(titular.getDni(), titular.getCorreo());

        var otraCuenta = cuenta("Otro visitante", "INQUILINO");
        String ajena = navegador.perform(get("/?vista=miscitas").with(como(otraCuenta))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(ajena).doesNotContain("Ver costos y datos del anuncio", titular.getNombreCompleto());

        actuarComo(visitante);
        servicio.cancelar(visita.getIdCita());
        consultas.update("UPDATE inmuebles SET estado_disponibilidad = 'ALQUILADO' WHERE id_inmueble = ?", anuncio.getIdInmueble());
        String historial = navegador.perform(get("/?vista=miscitas").with(como(visitante))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(historial).contains("Historial de visitas", "Ver costos y datos del anuncio", titular.getNombreCompleto());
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
        assertThat(citas.findById(cita.getIdCita()).orElseThrow().getEstadoCita()).isEqualTo(CitaVisita.CONFIRMADA);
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
    void dosSemanasDistintasAdmitenElMismoHorario() {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var visitante = cuenta("Visitante", "INQUILINO");
        var inmueble = propiedad(propietario);
        reservar(visitante, inmueble);
        var siguiente = OffsetDateTime.parse(TURNO).plusWeeks(1);
        var otra = servicio.reservar(datos(inmueble, siguiente.toString()));
        assertThat(otra.getInicioVisita().toInstant()).isEqualTo(siguiente.toInstant());
        assertThat(citas.count()).isEqualTo(2);
    }

    @Test
    void unVisitanteNoPuedeReservarDosInmueblesSimultaneamente() throws Exception {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var visitante = cuenta("Visitante", "INQUILINO");
        var inmuebles = List.of(propiedad(propietario), propiedad(cuenta("Otro propietario", "PROPIETARIO")));
        var barrera = new CyclicBarrier(2);
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            List<Callable<Integer>> tareas = inmuebles.stream().<Callable<Integer>>map(inmueble -> () -> {
                actuarComo(visitante);
                try {
                    barrera.await(5, TimeUnit.SECONDS);
                    servicio.reservar(datos(inmueble));
                    return 1;
                } catch (ExcepcionOperacion excepcion) {
                    assertThat(excepcion.getMessage()).contains("coincide con otra visita");
                    return 0;
                } finally { SecurityContextHolder.clearContext(); }
            }).toList();
            var resultados = ejecutor.invokeAll(tareas, 15, TimeUnit.SECONDS);
            assertThat(resultados.get(0).get() + resultados.get(1).get()).isEqualTo(1);
        }
        assertThat(citas.count()).isEqualTo(1);
    }

    @Test
    void unaReservaTomadaDesapareceDeLasOpcionesYElConflictoVuelveAlFormulario() throws Exception {
        var inmueble = propiedad(cuenta("Propietario", "PROPIETARIO"));
        reservar(cuenta("Primer visitante", "INQUILINO"), inmueble);
        var visitante = cuenta("Segundo visitante", "INQUILINO");
        String regreso = "/?vista=buscar&zona=Campoy";
        String ficha = regreso + "&inmueble=" + inmueble.getIdInmueble() + "&accion=ficha";
        String html = navegador.perform(get(ficha).with(como(visitante))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(html).contains("Fecha y hora disponibles").doesNotContain("value=\"" + TURNO + "\"");

        var resultado = navegador.perform(post("/visitas/agendar").with(como(visitante)).with(csrf())
                .accept(MediaType.TEXT_HTML).param("idInmueble", inmueble.getIdInmueble().toString())
                .param("telefonoInquilino", "900000001").param("fechaHoraVisita", TURNO).param("regreso", regreso))
                .andExpect(redirectedUrl(regreso + "&inmueble=" + inmueble.getIdInmueble() + "&accion=visita"))
                .andReturn();
        String recuperada = navegador.perform(get(resultado.getResponse().getRedirectedUrl()).with(como(visitante))
                        .flashAttrs(resultado.getFlashMap())).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(recuperada).contains("Ese turno acaba de ser reservado", "900000001", "data-modal-inicial=\"modalVisita");
    }

    @Test
    void unPerfilHeredadoSinHijosNoAdmiteDeclararlosEnLaReserva() {
        var inmueble = propiedad(cuenta("Propietario", "PROPIETARIO"));
        inmueble.setPerfilFamiliar("Pareja o persona sola");
        inmuebles.saveAndFlush(inmueble);
        actuarComo(cuenta("Visitante", "INQUILINO"));
        var datos = new DatosReserva(inmueble.getIdInmueble(), "900000001", TURNO, null, null, 2, null, 0);
        assertThatThrownBy(() -> servicio.reservar(datos)).isInstanceOf(ExcepcionOperacion.class)
                .hasMessageContaining("composición declarada");
        assertThat(citas.count()).isZero();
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
        navegador.perform(post("/visitas/agendar").with(como(inquilino)).with(csrf())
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
        var cita = reservar(inquilino, inmueble);
        String identificador = inmueble.getIdInmueble().toString();
        navegador.perform(post("/admin/rechazar").with(como(propietario)).with(csrf())
                .param("idInmueble", identificador)
                        .param("versionInmueble", inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getVersion().toString()).param("motivo", "Motivo de prueba válido"))
                .andExpect(status().isForbidden());
        for (String motivo : java.util.Arrays.asList(null, "", "   ", "\u00a0\u00a0\u00a0", "No", "x".repeat(501))) {
            var solicitud = post("/admin/rechazar").with(como(administrador)).with(csrf())
                    .param("idInmueble", identificador)
                        .param("versionInmueble", inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getVersion().toString());
            if (motivo != null) { solicitud.param("motivo", motivo); }
            navegador.perform(solicitud).andExpect(status().isBadRequest());
            assertThat(citas.findById(cita.getIdCita()).orElseThrow().getEstadoCita()).isEqualTo(CitaVisita.CONFIRMADA);
            assertThat(inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getMotivoRechazo()).isNull();
        }

        navegador.perform(post("/admin/rechazar").with(como(administrador)).with(csrf())
                .param("idInmueble", identificador)
                        .param("versionInmueble", inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getVersion().toString()).param("motivo", "El sustento corresponde a otra dirección."))
                .andExpect(status().is3xxRedirection());
        assertThat(citas.count()).isEqualTo(1);
        assertThat(inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getSelloVerificacion()).isEqualTo("RECHAZADO");
        var cancelada = citas.findById(cita.getIdCita()).orElseThrow();
        assertThat(cancelada.getEstadoCita()).isEqualTo(CitaVisita.CANCELADA);
        assertThat(cancelada.getIdCancelador()).isEqualTo(administrador.getIdUsuario());
        String html = navegador.perform(get("/?vista=miscitas").with(como(inquilino))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(html).contains("Historial de visitas", "Cancelada por retiro del anuncio")
                .doesNotContain("Cancelar visita");
    }
}
