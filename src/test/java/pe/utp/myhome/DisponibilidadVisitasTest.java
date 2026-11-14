package pe.utp.myhome;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.OffsetDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.visitas.CalendarioVisitas;
import pe.utp.myhome.visitas.CitaVisita;
import pe.utp.myhome.visitas.DatosDisponibilidad;
import pe.utp.myhome.visitas.DatosDisponibilidad.EntradaDia;
import pe.utp.myhome.visitas.DatosReserva;
import pe.utp.myhome.visitas.ServicioDisponibilidad;
import pe.utp.myhome.visitas.ServicioVisitas;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DisponibilidadVisitasTest extends PruebasBackendBase {
    @Autowired private ServicioVisitas visitas;
    @Autowired private ServicioDisponibilidad horarios;
    private Usuario propietario;
    private Usuario visitante;
    private Inmueble inmueble;
    private OffsetDateTime sabado;

    @BeforeEach
    void prepararAgenda() {
        propietario = cuenta("Propietario de la agenda", "PROPIETARIO");
        visitante = cuenta("Visitante de la agenda", "INQUILINO");
        inmueble = propiedad(propietario);
        sabado = CalendarioVisitas.ahora().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
                .withHour(10).withMinute(30).withSecond(0).withNano(0);
    }

    @Test
    void configuraFranjasSemanalesDesdeElFormularioYLaFichaOfreceDiasYHoras() throws Exception {
        String ruta = "/?vista=disponibilidad&inmueble=" + inmueble.getIdInmueble();
        String inicial = navegador.perform(get(ruta).with(como(propietario))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(inicial).contains("Disponibilidad de visitas", "Sábados a las 10:30 y 15:30");
        navegador.perform(cambioSemana(-1).with(como(propietario)).header("Origin", "http://localhost")
                        .param("sabado.inicios", "09:00", "13:00").param("sabado.fines", "10:45", "14:30"))
                .andExpect(redirectedUrl(ruta)).andExpect(flash().attributeExists("mensajeExito"));
        String ficha = navegador.perform(get("/?vista=buscar&inmueble=" + inmueble.getIdInmueble()).with(como(visitante)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(ficha).contains("data-selector-dia", "09:00 a 09:45", "13:45 a 14:30")
                .doesNotContain("10:30 a 11:15", "10:30 a 11:00", "10:45 a 11:30");
        actuarComo(propietario);
        assertThat(horarios.consultar(inmueble.getIdInmueble()).semana().get(5).franjas()).containsExactly(
                new ServicioDisponibilidad.Horas("09:00", "10:45"), new ServicioDisponibilidad.Horas("13:00", "14:30"));
    }

    @Test
    void lasExcepcionesSustituyenElHorarioYConservanLasVisitasConfirmadas() throws Exception {
        actuarComo(visitante);
        var reservada = visitas.reservar(datos(inmueble, sabado));
        var fecha = sabado.toLocalDate().toString();
        String destino = "/?vista=disponibilidad&inmueble=" + inmueble.getIdInmueble() + "#excepciones";
        navegador.perform(cambioExcepcion(-1, fecha, "cerrar")).andExpect(redirectedUrl(destino));
        assertThat(horas(inmueble, sabado, visitante)).isEmpty();
        actuarComo(visitante);
        assertThat(visitas.reservar(datos(inmueble, sabado)).getIdCita()).isEqualTo(reservada.getIdCita());
        assertThat(citas.findById(reservada.getIdCita()).orElseThrow().getEstadoCita()).isEqualTo(CitaVisita.CONFIRMADA);

        actuarComo(propietario);
        long version = horarios.consultar(inmueble.getIdInmueble()).version();
        navegador.perform(cambioExcepcion(version, fecha, "horario").param("franjas.inicios", "18:15", "20:15")
                        .param("franjas.fines", "19:00", "21:00")).andExpect(redirectedUrl(destino));
        assertThat(horas(inmueble, sabado, visitante)).containsExactly("18:15 a 19:00", "20:15 a 21:00");
        actuarComo(propietario);
        long actual = horarios.consultar(inmueble.getIdInmueble()).version();
        assertThat(actual).isGreaterThan(version);
        navegador.perform(cambioExcepcion(version, fecha, "eliminar")).andExpect(status().isConflict());
        navegador.perform(cambioExcepcion(actual, fecha, "eliminar")).andExpect(redirectedUrl(destino));
        assertThat(horas(inmueble, sabado, visitante)).containsExactly("15:30 a 16:15");
    }

    @Test
    void bloqueaEdicionesInvalidasAjenasYSinCsrf() throws Exception {
        var ajeno = cuenta("Propietario ajeno", "PROPIETARIO");
        navegador.perform(cambioSemana(-1).with(como(ajeno)).header("Origin", "http://localhost")).andExpect(status().isNotFound());
        navegador.perform(cambioSemana(-1).with(como(visitante)).header("Origin", "http://localhost")).andExpect(status().isForbidden());
        navegador.perform(cambioSemana(-1).with(como(propietario))).andExpect(status().isForbidden());
        navegador.perform(cambioSemana(-1).with(como(propietario)).header("Origin", "http://localhost")
                .param("sabado.inicios", "10:00", "10:30").param("sabado.fines", "11:00", "11:30")).andExpect(status().isBadRequest());
        var error = navegador.perform(cambioSemana(-1).with(como(propietario)).header("Origin", "http://localhost")
                .accept(MediaType.TEXT_HTML).param("sabado.inicios", "10:00").param("sabado.fines", "10:15"))
                .andExpect(flash().attributeExists("semanaPrevia", "mensajeError")).andReturn();
        String html = navegador.perform(get(error.getResponse().getRedirectedUrl()).with(como(propietario))
                        .flashAttrs(error.getFlashMap())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(html).contains("debe durar al menos 45 minutos", "value=\"10:15\"");
        navegador.perform(cambioExcepcion(-1, "2026-02-30", "cerrar")).andExpect(status().isBadRequest());
        navegador.perform(cambioExcepcion(-1, sabado.toLocalDate().toString(), "horario")).andExpect(status().isBadRequest());
        actuarComo(propietario);
        assertThat(horarios.consultar(inmueble.getIdInmueble()).version()).isEqualTo(-1);
    }

    @Test
    void dosReservasSimultaneasConInicioDistintoCompartenLaAgendaDelPropietario() throws Exception {
        Usuario otroVisitante = cuenta("Segundo visitante", "INQUILINO");
        Inmueble otro = propiedad(propietario);
        guardarSabado(otro, "11:00", "12:30");
        var barrera = new CyclicBarrier(2);
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var intentos = ejecutor.invokeAll(List.of(reservarEnParalelo(visitante, inmueble, sabado, barrera),
                    reservarEnParalelo(otroVisitante, otro, sabado.plusMinutes(30), barrera)), 15, TimeUnit.SECONDS);
            assertThat(List.of(intentos.get(0).get(), intentos.get(1).get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(citas.count()).isEqualTo(1);
        assertThat(horas(otro, sabado, otroVisitante)).containsExactly("11:45 a 12:30");
    }

    @Test
    void laAgendaPersonalCruzaAmbosRolesYAdmiteTurnosContiguos() {
        Usuario anfitrion = cuenta("Otro anfitrión", "PROPIETARIO");
        Inmueble otro = propiedad(anfitrion);
        actuarComo(visitante);
        visitas.reservar(datos(inmueble, sabado));
        guardarSabado(otro, "11:00", "12:30");
        actuarComo(propietario);
        assertThatThrownBy(() -> visitas.reservar(datos(otro, sabado.plusMinutes(30))))
                .isInstanceOf(ExcepcionOperacion.class).hasMessageContaining("coincide con otra visita");
        var contigua = visitas.reservar(datos(otro, sabado.plusMinutes(75)));
        assertThat(contigua.getEstadoCita()).isEqualTo(CitaVisita.CONFIRMADA);
        assertThat(horas(otro, sabado, visitante)).isEmpty();
    }

    @Test
    void laVentanaDeVeintiochoDiasRespetaLaHoraDeLimaYOmiteIniciosVencidos() {
        String inicio = "10:30";
        guardarSabado(inmueble, inicio, "12:00");
        OffsetDateTime limite = sabado;
        OffsetDateTime ahora = limite.minusDays(28).withOffsetSameInstant(java.time.ZoneOffset.UTC);
        var dias = visitas.disponibilidad(inmueble, visitante.getIdUsuario(), ahora);
        assertThat(dias.getFirst().turnos()).extracting(ServicioVisitas.TurnoDisponible::etiqueta).containsExactly("11:15 a 12:00");
        assertThat(dias.getLast().fecha()).isEqualTo(limite.toLocalDate());
        assertThat(dias.getLast().turnos()).extracting(ServicioVisitas.TurnoDisponible::valor).containsExactly(limite.toString());
    }

    private Callable<Boolean> reservarEnParalelo(Usuario cuenta, Inmueble propiedad, OffsetDateTime turno, CyclicBarrier barrera) {
        return () -> {
            actuarComo(cuenta);
            try {
                barrera.await(5, TimeUnit.SECONDS);
                visitas.reservar(datos(propiedad, turno));
                return true;
            } catch (ExcepcionOperacion excepcion) {
                assertThat(excepcion.getMessage()).contains("coincide con otra visita");
                return false;
            } finally {
                SecurityContextHolder.clearContext();
            }
        };
    }

    private List<String> horas(Inmueble propiedad, OffsetDateTime fecha, Usuario cuenta) {
        return visitas.disponibilidad(propiedad, cuenta.getIdUsuario(), CalendarioVisitas.ahora()).stream()
                .filter(dia -> dia.fecha().equals(fecha.toLocalDate())).flatMap(dia -> dia.turnos().stream())
                .map(ServicioVisitas.TurnoDisponible::etiqueta).toList();
    }

    private void guardarSabado(Inmueble propiedad, String inicio, String fin) {
        actuarComo(usuarios.findById(propiedad.getIdPropietario()).orElseThrow());
        var franjas = new EntradaDia(List.of(inicio), List.of(fin));
        horarios.guardarSemana(propiedad.getIdInmueble(), -1L,
                new DatosDisponibilidad("propio", null, null, null, null, null, franjas, null));
    }

    private DatosReserva datos(Inmueble propiedad, OffsetDateTime turno) {
        return new DatosReserva(propiedad.getIdInmueble(), "900000001", turno.toString(), "No", null, 0, null, 0);
    }

    private MockHttpServletRequestBuilder cambioSemana(long version) {
        return post("/visitas/disponibilidad/semana").param("idInmueble", inmueble.getIdInmueble().toString())
                .param("version", Long.toString(version)).param("modalidad", "propio");
    }

    private MockHttpServletRequestBuilder cambioExcepcion(long version, String fecha, String modalidad) {
        return post("/visitas/disponibilidad/excepcion").with(como(propietario)).header("Origin", "http://localhost")
                .param("idInmueble", inmueble.getIdInmueble().toString()).param("version", Long.toString(version))
                .param("fecha", fecha).param("modalidad", modalidad);
    }
}
