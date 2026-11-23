package pe.utp.myhome;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import pe.utp.myhome.alquileres.PropuestaAlquiler;
import pe.utp.myhome.alquileres.ServicioAlquileres;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.notificaciones.ServicioNotificaciones;
import pe.utp.myhome.visitas.CalendarioVisitas;
import pe.utp.myhome.visitas.DatosReserva;
import pe.utp.myhome.visitas.ServicioVisitas;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class NotificacionesWebTest extends PruebasBackendBase {
    @Autowired private ServicioAlquileres alquileres;
    @Autowired private ServicioVisitas visitas;
    @Autowired private ServicioNotificaciones servicio;
    private Usuario propietario;
    private Usuario inquilino;
    private Usuario ajeno;
    private PropuestaAlquiler propuesta;
    private Long identificador;
    private Inmueble inmueble;

    @BeforeEach
    void prepararBandeja() {
        propietario = cuenta("Propietario de notificación privada", "PROPIETARIO");
        inquilino = cuenta("Inquilino destinatario", "INQUILINO");
        ajeno = cuenta("Usuario ajeno", "INQUILINO");
        inmueble = propiedad(propietario);
        actuarComo(inquilino);
        var cita = iniciarVisita(visitas.reservar(datos(0)));
        notificaciones.deleteAll(); // El aviso inicial de reserva se verifica en AvisosActividadWebTest.
        actuarComo(propietario);
        propuesta = alquileres.proponer(cita.getIdCita(), inmueble.getVersion(), acuerdoDePrueba());
        identificador = notificaciones.findAll().getFirst().getIdNotificacion();
    }

    @Test
    void bandejaYContadorSoloMuestranAvisosDeLaCuentaActualSinMarcarPorGet() throws Exception {
        navegador.perform(get("/").param("vista", "notificaciones")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/?vista=login"));
        assertThat(pagina(inquilino, false, 1)).contains("Nueva propuesta de alquiler", "Propietario de notificación privada",
                "aria-label=\"Avisos: 1 sin leer\"", "Marcar como leída", "noindex, nofollow");
        assertThat(pagina(ajeno, false, 1)).contains("Tu bandeja está vacía", "aria-label=\"Avisos: 0 sin leer\"")
                .doesNotContain("Propietario de notificación privada", "Nueva propuesta de alquiler", "idNotificacion");
        assertThat(notificaciones.findById(identificador).orElseThrow().isLeida()).isFalse();
    }

    @Test
    void abrirMarcaLeidaYVuelveALaPropuestaSinAceptarla() throws Exception {
        navegador.perform(post("/notificaciones/abrir").with(como(inquilino)).header("Origin", "http://localhost")
                        .param("idNotificacion", identificador.toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/?vista=miscitas#propuesta-" + propuesta.getIdPropuesta()));
        assertThat(pagina(inquilino, false, 1)).contains("aria-label=\"Avisos: 0 sin leer\"", ">Leída</span>")
                .doesNotContain("Marcar como leída", "Marcar todas como leídas");
        assertThat(propuestas.findById(propuesta.getIdPropuesta()).orElseThrow().isPendiente()).isTrue();
    }

    @Test
    void unIdentificadorAjenoNoPermiteAbrirNiMarcarYLaLecturaMasivaEsPrivada() throws Exception {
        for (String accion : new String[]{"abrir", "leer"}) {
            navegador.perform(post("/notificaciones/" + accion).with(como(ajeno)).header("Origin", "http://localhost")
                            .param("idNotificacion", identificador.toString()))
                    .andExpect(status().isNotFound());
        }
        navegador.perform(post("/notificaciones/leer-todas").with(como(ajeno)).header("Origin", "http://localhost"))
                .andExpect(status().is3xxRedirection());
        assertThat(notificaciones.findById(identificador).orElseThrow().isLeida()).isFalse();
    }

    @Test
    void escriturasExigenProteccionDeOrigenYCamposPermitidos() throws Exception {
        for (String accion : new String[]{"abrir", "leer", "leer-todas"}) {
            navegador.perform(post("/notificaciones/" + accion).with(como(inquilino)))
                    .andExpect(status().isForbidden());
            navegador.perform(get("/notificaciones/" + accion).with(como(inquilino)))
                    .andExpect(status().isForbidden());
        }
        navegador.perform(post("/notificaciones/leer").with(como(inquilino)).header("Origin", "https://otro.invalid")
                        .param("idNotificacion", identificador.toString()))
                .andExpect(status().isForbidden());
        for (String campo : new String[]{"idDestinatario", "regreso", "tipo", "fechaLectura"}) {
            navegador.perform(post("/notificaciones/abrir").with(como(inquilino)).header("Origin", "http://localhost")
                            .param("idNotificacion", identificador.toString()).param(campo, "1"))
                    .andExpect(status().isBadRequest());
        }
        navegador.perform(post("/notificaciones/leer").with(como(inquilino)).header("Origin", "http://localhost")
                        .param("idNotificacion", identificador.toString(), identificador.toString()))
                .andExpect(status().isBadRequest());
        navegador.perform(post("/notificaciones/leer").with(como(inquilino)).header("Origin", "http://localhost")
                        .param("idNotificacion", identificador.toString()).param("pagina", "0"))
                .andExpect(status().isBadRequest());
        assertThat(notificaciones.findById(identificador).orElseThrow().isLeida()).isFalse();
    }

    @Test
    void marcarLeidaConservaElFiltroYUnaPaginaVaciaMuestraElEstadoCorrecto() throws Exception {
        navegador.perform(post("/notificaciones/leer").with(como(inquilino)).header("Origin", "http://localhost")
                        .param("idNotificacion", identificador.toString()).param("soloNoLeidas", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/?vista=notificaciones&soloNoLeidas=true&pagina=1"));
        assertThat(pagina(inquilino, true, 800)).contains("No tienes notificaciones sin leer.")
                .doesNotContain("Ver propuesta", "Anterior", "Siguiente");
        assertThat(pagina(inquilino, false, 1)).contains("Nueva propuesta de alquiler", ">Leída</span>");
    }

    @Test
    void avisoDeVisitaCanceladaAbreSuRegistroDeHistorial() throws Exception {
        actuarComo(ajeno);
        var cita = visitas.reservar(datos(1));
        actuarComo(inquilino);
        alquileres.aceptar(propuesta.getIdPropuesta());
        actuarComo(ajeno);
        var aviso = servicio.listar(1, true).getContent().getFirst();
        navegador.perform(post("/notificaciones/abrir").with(como(ajeno)).header("Origin", "http://localhost")
                        .param("idNotificacion", aviso.getIdNotificacion().toString()))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/?vista=miscitas#visita-" + cita.getIdCita()));
        String historial = navegador.perform(get("/?vista=miscitas").with(como(ajeno))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(historial).contains("id=\"visita-" + cita.getIdCita() + "\"", "Cancelada por alquiler confirmado");
    }

    @Test
    void contenidoSeEscapaYLaBandejaOfreceNavegacionEntrePaginas() throws Exception {
        actuarComo(propietario);
        alquileres.retirar(propuesta.getIdPropuesta());
        inmueble.setTitulo("Departamento <script>alert(1)</script>");
        inmueble = inmuebles.saveAndFlush(inmueble);
        Long idCita = propuesta.getIdCita();
        for (int indice = 0; indice < 10; indice++) {
            var nueva = alquileres.proponer(idCita, inmueble.getVersion(), acuerdoDePrueba());
            alquileres.retirar(nueva.getIdPropuesta());
        }
        String bandeja = pagina(inquilino, false, 1);
        assertThat(bandeja).contains("&lt;script&gt;alert(1)&lt;/script&gt;", "Siguiente", "Página 1 de 2")
                .doesNotContain("<script>alert(1)</script>");
        assertThat(pagina(inquilino, false, 2)).contains("Anterior", "Página 2 de 2").doesNotContain(">Siguiente</a>");
        navegador.perform(post("/notificaciones/leer-todas").with(como(inquilino)).header("Origin", "http://localhost")
                        .param("soloNoLeidas", "true"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/?vista=notificaciones&soloNoLeidas=true&pagina=1"));
        assertThat(pagina(inquilino, true, 1)).contains("No tienes notificaciones sin leer.");
    }

    private String pagina(Usuario usuario, boolean soloNoLeidas, int pagina) throws Exception {
        return navegador.perform(get("/").param("vista", "notificaciones").param("pagina", String.valueOf(pagina))
                        .param("soloNoLeidas", String.valueOf(soloNoLeidas)).with(como(usuario)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private DatosReserva datos(int semana) {
        String turno = CalendarioVisitas.ahora().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
                .withHour(10).withMinute(30).withSecond(0).withNano(0).plusWeeks(semana).toString();
        return new DatosReserva(inmueble.getIdInmueble(), "999111222", turno, "No", "No", 0, "No", 0);
    }
}
