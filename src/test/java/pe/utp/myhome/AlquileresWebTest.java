package pe.utp.myhome;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import pe.utp.myhome.alquileres.ServicioAlquileres;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.visitas.CalendarioVisitas;
import pe.utp.myhome.visitas.CitaVisita;
import pe.utp.myhome.visitas.DatosReserva;
import pe.utp.myhome.visitas.ServicioVisitas;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AlquileresWebTest extends PruebasBackendBase {
    @Autowired private ServicioAlquileres alquileres;
    @Autowired private ServicioVisitas visitas;
    private Usuario propietario;
    private Usuario inquilino;
    private Usuario ajeno;
    private Inmueble inmueble;
    private CitaVisita cita;

    @BeforeEach
    void prepararRecorrido() {
        propietario = cuenta("Propietario de la propuesta privada", "PROPIETARIO");
        inquilino = cuenta("Inquilino de la propuesta privada", "INQUILINO");
        ajeno = cuenta("Usuario ajeno", "INQUILINO");
        inmueble = propiedad(propietario);
        actuarComo(inquilino);
        String turno = CalendarioVisitas.ahora().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
                .withHour(10).withMinute(30).withSecond(0).withNano(0).toString();
        cita = iniciarVisita(visitas.reservar(new DatosReserva(inmueble.getIdInmueble(), "999111222", turno, "No", "No", 0, "No", 0)));
    }

    @Test
    void laAgendaYElServidorEsperanHastaElInicioDeLaVisita() throws Exception {
        var inicio = CalendarioVisitas.ahora().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
                .withHour(15).withMinute(30).withSecond(0).withNano(0);
        cita.setInicioVisita(inicio);
        cita = citas.saveAndFlush(cita);
        assertThat(cita.permiteProponer(inicio.minusNanos(1))).isFalse();
        assertThat(cita.permiteProponer(inicio.withOffsetSameInstant(java.time.ZoneOffset.UTC))).isTrue();
        assertThat(cita.permiteProponer(inicio.plusNanos(1))).isTrue();
        assertThat(pagina("agenda", propietario)).contains("Podrás proponer el alquiler desde el inicio", "15:30")
                .doesNotContain("Enviar propuesta al inquilino");
        navegador.perform(post("/alquileres/proponer").with(como(propietario)).header("Origin", "http://localhost")
                        .param("idCita", cita.getIdCita().toString()).param("versionInmueble", inmueble.getVersion().toString())
                        .params(formularioAcuerdo()))
                .andExpect(status().isConflict());
        assertThat(propuestas.count()).isZero();
        iniciarVisita(cita);
        assertThat(pagina("agenda", propietario)).contains("Enviar propuesta al inquilino");
    }

    @Test
    void propietarioEInquilinoCompletanElRecorridoDesdeSusPaneles() throws Exception {
        String agenda = pagina("agenda", propietario);
        assertThat(agenda).contains("Proponer alquiler", "Enviar propuesta al inquilino", "versionInmueble");
        navegador.perform(post("/alquileres/proponer").with(como(propietario)).header("Origin", "http://localhost")
                        .param("idCita", cita.getIdCita().toString()).param("versionInmueble", inmueble.getVersion().toString())
                        .params(formularioAcuerdo()))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/?vista=agenda#propuestas-alquiler"));
        var propuesta = propuestas.findAll().getFirst();
        assertThat(pagina("agenda", propietario)).contains("Pendiente de respuesta del inquilino", "Retirar propuesta")
                .doesNotContain("Enviar propuesta al inquilino");
        assertThat(pagina("miscitas", inquilino)).contains("Propietario de la propuesta privada", "1,000.00",
                "Aceptar propuesta de alquiler", "Inicio acordado", "Condiciones", acuerdoDePrueba().detalle());
        navegador.perform(post("/alquileres/aceptar").with(como(inquilino)).header("Origin", "http://localhost")
                        .param("idPropuesta", propuesta.getIdPropuesta().toString()))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/?vista=miscitas#propuestas-alquiler"));
        assertThat(pagina("miscitas", inquilino)).contains("Alquiler confirmado por ambas partes")
                .contains("Ver registro del alquiler").doesNotContain("Aceptar propuesta de alquiler");
        assertThat(pagina("agenda", propietario)).contains("Alquiler confirmado por ambas partes").doesNotContain("Retirar propuesta");
        assertThat(pagina("publicar", propietario)).contains("Alquilado · sin nuevas visitas");
        String enlace = "/?vista=buscar&inmueble=" + inmueble.getIdInmueble();
        String catalogo = navegador.perform(get(enlace)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(catalogo).contains("El anuncio ya no está disponible en esta búsqueda.");
    }

    @Test
    void panelMuestraReservasFuturasYPropuestasPendientesSoloASusParticipantes() throws Exception {
        actuarComo(inquilino);
        String turno = CalendarioVisitas.ahora().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
                .withHour(10).withMinute(30).withSecond(0).withNano(0).toString();
        var futura = visitas.reservar(new DatosReserva(inmueble.getIdInmueble(), "999111222", turno, "No", "No", 0, "No", 0));
        actuarComo(propietario);
        var propuesta = alquileres.proponer(cita.getIdCita(), inmueble.getVersion(), acuerdoDePrueba());

        String panelInquilino = pagina("panel", inquilino);
        assertThat(panelInquilino).contains("vista=miscitas#visita-" + futura.getIdCita(),
                        "vista=miscitas#propuesta-" + propuesta.getIdPropuesta())
                .doesNotContain("vista=miscitas#visita-" + cita.getIdCita() + "\"");
        assertThat(pagina("panel", propietario)).contains("vista=agenda#visita-" + futura.getIdCita(), "Propuestas en espera")
                .doesNotContain("vista=agenda#visita-" + cita.getIdCita() + "\"", inquilino.getDni());
        assertThat(pagina("panel", ajeno)).doesNotContain(inmueble.getTitulo(), "#propuesta-" + propuesta.getIdPropuesta());
        assertThat(pagina("panel", cuenta("Otro propietario", "PROPIETARIO"))).doesNotContain(inmueble.getTitulo());
    }

    @Test
    void noExponePropuestasAUsuariosAjenosNiPermiteResolverlas() throws Exception {
        actuarComo(propietario);
        var propuesta = alquileres.proponer(cita.getIdCita(), inmueble.getVersion(), acuerdoDePrueba());
        assertThat(pagina("miscitas", ajeno)).contains("Todavía no has recibido propuestas de alquiler.")
                .doesNotContain("Propietario de la propuesta privada", "Inquilino de la propuesta privada", "idPropuesta");
        for (String accion : new String[]{"aceptar", "rechazar"}) {
            navegador.perform(post("/alquileres/" + accion).with(como(ajeno)).header("Origin", "http://localhost")
                            .param("idPropuesta", propuesta.getIdPropuesta().toString()))
                    .andExpect(status().isForbidden());
        }
        navegador.perform(post("/alquileres/retirar").with(como(ajeno)).header("Origin", "http://localhost")
                        .param("idPropuesta", propuesta.getIdPropuesta().toString()))
                .andExpect(status().isForbidden());
        assertThat(propuestas.findById(propuesta.getIdPropuesta()).orElseThrow().isPendiente()).isTrue();
    }

    @Test
    void formulariosRechazanIdentidadesImportesYCamposRepetidos() throws Exception {
        navegador.perform(post("/alquileres/proponer").with(como(inquilino)).header("Origin", "http://localhost")
                        .param("idCita", cita.getIdCita().toString()).param("versionInmueble", inmueble.getVersion().toString()))
                .andExpect(status().isForbidden());
        for (String campo : new String[]{"idInquilino", "idPropietario", "precioMensualSoles", "garantiaSoles", "estado"}) {
            navegador.perform(post("/alquileres/proponer").with(como(propietario)).header("Origin", "http://localhost")
                            .param("idCita", cita.getIdCita().toString()).param("versionInmueble", inmueble.getVersion().toString())
                            .param(campo, "1"))
                    .andExpect(status().isBadRequest());
        }
        navegador.perform(post("/alquileres/proponer").with(como(propietario)).header("Origin", "http://localhost")
                        .param("idCita", cita.getIdCita().toString(), cita.getIdCita().toString())
                        .param("versionInmueble", inmueble.getVersion().toString()))
                .andExpect(status().isBadRequest());
        assertThat(propuestas.count()).isZero();
    }

    @Test
    void accionesRequierenProteccionDeSolicitudYNoSeEjecutanPorGet() throws Exception {
        navegador.perform(post("/alquileres/proponer").with(como(propietario))
                        .param("idCita", cita.getIdCita().toString()).param("versionInmueble", inmueble.getVersion().toString()))
                .andExpect(status().isForbidden());
        actuarComo(propietario);
        var propuesta = alquileres.proponer(cita.getIdCita(), inmueble.getVersion(), acuerdoDePrueba());
        for (String accion : new String[]{"aceptar", "rechazar", "retirar"}) {
            navegador.perform(get("/alquileres/" + accion).with(como(inquilino))
                            .param("idPropuesta", propuesta.getIdPropuesta().toString()))
                    .andExpect(status().isForbidden());
        }
        navegador.perform(post("/alquileres/aceptar").with(como(inquilino)).header("Origin", "https://otro.invalid")
                        .param("idPropuesta", propuesta.getIdPropuesta().toString()))
                .andExpect(status().isForbidden());
        assertThat(propuestas.findById(propuesta.getIdPropuesta()).orElseThrow().isPendiente()).isTrue();
    }

    @Test
    void elErrorDeNegocioVuelveAlPanelConUnMensaje() throws Exception {
        actuarComo(propietario);
        var propuesta = alquileres.proponer(cita.getIdCita(), inmueble.getVersion(), acuerdoDePrueba());
        alquileres.retirar(propuesta.getIdPropuesta());
        navegador.perform(post("/alquileres/aceptar").with(como(inquilino)).header("Origin", "http://localhost")
                        .header("Accept", "text/html").param("idPropuesta", propuesta.getIdPropuesta().toString()))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/?vista=miscitas#propuestas-alquiler"))
                .andExpect(flash().attribute("mensajeError", "Esta propuesta ya fue resuelta. Actualiza la página."));
    }

    private org.springframework.util.MultiValueMap<String, String> formularioAcuerdo() {
        var acuerdo = acuerdoDePrueba();
        var formulario = new org.springframework.util.LinkedMultiValueMap<String, String>();
        formulario.add("fechaInicio", acuerdo.inicio().toString());
        formulario.add("fechaFin", acuerdo.fin().toString());
        formulario.add("condiciones", acuerdo.detalle());
        return formulario;
    }

    private String pagina(String vista, Usuario usuario) throws Exception {
        return navegador.perform(get("/").param("vista", vista).with(como(usuario)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
