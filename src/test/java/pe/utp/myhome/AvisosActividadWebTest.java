package pe.utp.myhome;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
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
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AvisosActividadWebTest extends PruebasBackendBase {
    @Autowired private ServicioInmuebles publicaciones;
    @Autowired private ServicioVisitas visitas;
    @Autowired private ServicioNotificaciones avisos;
    private Usuario propietario;
    private Usuario visitante;
    private Usuario administrador;
    private Inmueble inmueble;

    @BeforeEach
    void prepararEnlaces() {
        propietario = cuenta("Propietario de enlaces", "PROPIETARIO");
        visitante = cuenta("Visitante de enlaces", "INQUILINO");
        administrador = cuenta("Revisor de enlaces", "ADMIN");
        inmueble = propiedad(propietario);
    }

    @Test
    void abrirDecisionLlevaAlEventoExactoYUnVisitanteNoPuedeLeerla() throws Exception {
        actuarComo(administrador);
        publicaciones.rechazar(inmueble.getIdInmueble(), "Primer motivo privado");
        actuarComo(propietario);
        Notificacion primera = ultimoAviso();
        Inmueble actual = inmuebles.findById(inmueble.getIdInmueble()).orElseThrow();
        publicaciones.reenviar(actual.getIdInmueble(), actual.getVersion(), DatosPublicacion.desde(actual));
        actuarComo(administrador);
        publicaciones.rechazar(inmueble.getIdInmueble(), "Segundo motivo privado");
        abrir(propietario, primera, "/?vista=historial-anuncio&inmueble=" + inmueble.getIdInmueble() + "#evento-" + primera.getIdReferencia());
        String historial = navegador.perform(get("/").with(como(propietario)).param("vista", "historial-anuncio")
                        .param("inmueble", inmueble.getIdInmueble().toString())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(historial).contains("Primer motivo privado", "Segundo motivo privado", "id=\"evento-" + primera.getIdReferencia() + "\"");
        navegador.perform(post("/notificaciones/abrir").with(como(visitante)).with(csrf())
                .param("idNotificacion", primera.getIdNotificacion().toString())).andExpect(status().isNotFound());
        assertThat(inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getSelloVerificacion()).isEqualTo("RECHAZADO");
    }

    @Test
    void avisosDelPropietarioAbrenLaFilaDeAgendaAntesYDespuesDeCancelar() throws Exception {
        CitaVisita cita = reservar();
        actuarComo(propietario);
        Notificacion reserva = ultimoAviso();
        assertThat(reserva.getTipo()).isEqualTo(TipoNotificacion.VISITA_RESERVADA);
        abrir(propietario, reserva, "/?vista=agenda#visita-" + cita.getIdCita());
        assertThat(agenda()).contains("id=\"visita-" + cita.getIdCita() + "\"", visitante.getNombreCompleto());
        actuarComo(visitante);
        visitas.cancelar(cita.getIdCita());
        actuarComo(propietario);
        abrir(propietario, ultimoAviso(), "/?vista=agenda#visita-" + cita.getIdCita());
        assertThat(agenda()).contains("Historial de visitas", "id=\"visita-" + cita.getIdCita() + "\"");
    }

    @Test
    void avisoAlVisitanteAbreSuVisitaCanceladaSinMostrarMotivosPrivados() throws Exception {
        CitaVisita cita = reservar();
        actuarComo(administrador);
        publicaciones.rechazar(inmueble.getIdInmueble(), "Motivo privado para el propietario");
        actuarComo(visitante);
        abrir(visitante, ultimoAviso(), "/?vista=miscitas#visita-" + cita.getIdCita());
        String historial = navegador.perform(get("/").with(como(visitante)).param("vista", "miscitas"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(historial).contains("id=\"visita-" + cita.getIdCita() + "\"", "Cancelada por retiro del anuncio")
                .doesNotContain("Motivo privado para el propietario");
    }

    private void abrir(Usuario cuenta, Notificacion aviso, String destino) throws Exception {
        navegador.perform(post("/notificaciones/abrir").with(como(cuenta)).with(csrf())
                .param("idNotificacion", aviso.getIdNotificacion().toString())).andExpect(redirectedUrl(destino));
        assertThat(notificaciones.findById(aviso.getIdNotificacion()).orElseThrow().isLeida()).isTrue();
    }

    private Notificacion ultimoAviso() { return avisos.listar(1, true).getContent().getFirst(); }

    private String agenda() throws Exception {
        return navegador.perform(get("/").with(como(propietario)).param("vista", "agenda")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private CitaVisita reservar() {
        actuarComo(visitante);
        String turno = CalendarioVisitas.ahora().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
                .withHour(10).withMinute(30).withSecond(0).withNano(0).toString();
        return visitas.reservar(new DatosReserva(inmueble.getIdInmueble(), "999111222", turno, "No", "No", 0, "No", 0));
    }
}
