package pe.utp.myhome;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.utp.myhome.alquileres.ServicioAlquileres;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.mensajes.ServicioChat;
import pe.utp.myhome.visitas.CalendarioVisitas;
import pe.utp.myhome.visitas.DatosReserva;
import pe.utp.myhome.visitas.ServicioVisitas;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VigenciaAnunciosWebTest extends PruebasBackendBase {
    @Autowired private ServicioVisitas agenda;
    @Autowired private ServicioAlquileres alquileres;
    @Autowired private ServicioChat mensajes;
    @Autowired private ServicioInmuebles anuncios;

    @Test
    void avisaPasadosTreintaDiasYExigeVersionTitularYAprobacionParaReactivar() throws Exception {
        var titular = cuenta("Titular del anuncio", "PROPIETARIO");
        var otro = cuenta("Otro propietario", "PROPIETARIO");
        var inmueble = propiedad(titular);
        consultas.update("UPDATE inmuebles SET fecha_revision = ? WHERE id_inmueble = ?",
                CalendarioVisitas.ahora().minusDays(31), inmueble.getIdInmueble());
        assertThat(pagina(get("/?vista=panel").with(como(titular)))).contains("Confirma la disponibilidad de 1 anuncio.");
        assertThat(pagina(get("/?vista=buscar"))).contains(inmueble.getTitulo());
        navegador.perform(vigencia(otro, inmueble, "PAUSAR")).andExpect(status().isNotFound());
        navegador.perform(vigencia(titular, inmueble, "CONFIRMAR")).andExpect(status().is3xxRedirection());
        var confirmado = buscar(inmueble);
        assertThat(confirmado.getDisponibilidadConfirmadaEn()).isNotNull();
        assertThat(pagina(get("/?vista=panel").with(como(titular)))).contains("Última confirmación el")
                .doesNotContain("Confirma la disponibilidad de 1 anuncio.");
        navegador.perform(vigencia(titular, inmueble, "PAUSAR")).andExpect(status().isConflict());
        navegador.perform(vigencia(titular, confirmado, "PAUSAR")).andExpect(status().is3xxRedirection());
        assertThat(pagina(get("/?vista=publicar").with(como(titular)))).contains("Pausado", "Reactivar");
        assertThat(pagina(get("/?vista=buscar&modo=mapa"))).doesNotContain(inmueble.getTitulo());
        assertThat(pagina(get("/?vista=buscar&inmueble=" + inmueble.getIdInmueble() + "&accion=ficha")))
                .doesNotContain(inmueble.getTitulo());

        var mesa = cuenta("Mesa", "ADMIN");
        actuarComo(mesa);
        anuncios.rechazar(inmueble.getIdInmueble(), "Revisar datos registrados.");
        navegador.perform(vigencia(titular, buscar(inmueble), "REACTIVAR")).andExpect(status().isConflict());
        actuarComo(mesa);
        anuncios.aprobar(inmueble.getIdInmueble(), null);
        assertThat(buscar(inmueble).isPausado()).isTrue();
        navegador.perform(vigencia(titular, buscar(inmueble), "REACTIVAR")).andExpect(status().is3xxRedirection());
        assertThat(buscar(inmueble).isPausado()).isFalse();
        assertThat(pagina(get("/?vista=buscar&modo=mapa"))).contains(inmueble.getTitulo(), "id=\"datosMapa\"");
    }

    @Test
    void unaPausaConservaLaCitaYElChatExistentesYPermiteAceptarLaPropuestaEmitida() throws Exception {
        var propietario = cuenta("Titular", "PROPIETARIO");
        var visitante = cuenta("Visitante con propuesta", "INQUILINO");
        var nuevo = cuenta("Visitante nuevo", "INQUILINO");
        var inmueble = propiedad(propietario);
        actuarComo(visitante);
        var anterior = iniciarVisita(agenda.reservar(new DatosReserva(inmueble.getIdInmueble(), "999111222", turno(30),
                "No", "No", 0, "No", 0)));
        var futura = agenda.reservar(new DatosReserva(inmueble.getIdInmueble(), "999111222", turno(30), "No", "No", 0, "No", 0));
        long hilo = mensajes.enviar(null, inmueble.getIdInmueble(), "Consulta por la vivienda");
        actuarComo(propietario);
        var propuesta = alquileres.proponer(anterior.getIdCita(), inmueble.getVersion(), acuerdoDePrueba());

        navegador.perform(vigencia(propietario, inmueble, "PAUSAR")).andExpect(status().is3xxRedirection());
        assertThat(citas.findById(futura.getIdCita()).orElseThrow().getEstadoCita()).isEqualTo("CONFIRMADA");
        assertThat(propuestas.findById(propuesta.getIdPropuesta()).orElseThrow().isPendiente()).isTrue();
        assertThat(pagina(get("/?vista=agenda").with(como(propietario)))).contains(inmueble.getTitulo(), "Retirar propuesta");
        navegador.perform(reservar(nuevo, inmueble)).andExpect(status().isConflict());
        navegador.perform(get(ServicioChat.rutaInicio(inmueble.getIdInmueble())).with(como(nuevo))).andExpect(status().isNotFound());
        navegador.perform(post("/mensajes/enviar").with(como(nuevo)).with(csrf())
                .param("inmueble", inmueble.getIdInmueble().toString()).param("contenido", "Consulta nueva de la vivienda"))
                .andExpect(status().isConflict());
        assertThat(pagina(get(ServicioChat.ruta(hilo)).with(como(visitante)))).contains("Consulta por la vivienda");
        actuarComo(visitante);
        assertThat(mensajes.enviar(hilo, null, "Coordinemos la visita registrada")).isEqualTo(hilo);
        navegador.perform(post("/alquileres/aceptar").with(como(visitante)).with(csrf())
                .param("idPropuesta", propuesta.getIdPropuesta().toString())).andExpect(status().is3xxRedirection());
        var alquilado = buscar(inmueble);
        assertThat(alquilado.getEstadoDisponibilidad()).isEqualTo(Inmueble.ALQUILADO);
        assertThat(alquilado.isPausado()).isFalse();
        navegador.perform(vigencia(propietario, alquilado, "REACTIVAR")).andExpect(status().isConflict());
    }

    @Test
    void unaCuentaNoHabilitadaOcultaLaFichaYBloqueaNuevasReservas() throws Exception {
        var titular = cuenta("Cuenta no habilitada", "PROPIETARIO");
        var visitante = cuenta("Visitante", "INQUILINO");
        var inmueble = propiedad(titular);
        consultas.update("UPDATE usuarios SET estado_cuenta = 'REQUIERE_RESTABLECIMIENTO' WHERE id_usuario = ?", titular.getIdUsuario());
        assertThat(pagina(get("/?vista=buscar"))).doesNotContain(inmueble.getTitulo());
        assertThat(pagina(get("/?vista=buscar&modo=mapa&inmueble=" + inmueble.getIdInmueble() + "&accion=ficha")))
                .doesNotContain(inmueble.getTitulo(), "id=\"datosMapa\"");
        navegador.perform(reservar(visitante, inmueble)).andExpect(status().isConflict());
    }

    @Test
    void pausarYReservarEnParaleloRespetanElOrdenDeBloqueoDelInmueble() throws Exception {
        var titular = cuenta("Propietario concurrente", "PROPIETARIO");
        var visitante = cuenta("Visitante concurrente", "INQUILINO");
        var inmueble = propiedad(titular);
        var salida = new CountDownLatch(1);
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var pausa = ejecutor.submit(() -> {
                salida.await();
                return navegador.perform(vigencia(titular, inmueble, "PAUSAR")).andReturn().getResponse().getStatus();
            });
            var reserva = ejecutor.submit(() -> {
                salida.await();
                return navegador.perform(reservar(visitante, inmueble)).andReturn().getResponse().getStatus();
            });
            salida.countDown();
            assertThat(pausa.get(8, TimeUnit.SECONDS)).isEqualTo(302);
            int resultado = reserva.get(8, TimeUnit.SECONDS);
            assertThat(resultado).isIn(302, 409);
            assertThat(citas.count()).isEqualTo(resultado == 302 ? 1 : 0);
        }
        navegador.perform(reservar(visitante, inmueble)).andExpect(status().isConflict());
    }

    private MockHttpServletRequestBuilder reservar(Usuario visitante, Inmueble inmueble) {
        return post("/visitas/agendar").with(como(visitante)).with(csrf()).param("idInmueble", inmueble.getIdInmueble().toString())
                .param("telefonoInquilino", "999111222").param("fechaHoraVisita", turno(30))
                .param("conPareja", "No").param("tieneHijos", "No").param("cantidadHijosCita", "0")
                .param("tieneMascotas", "No").param("cantidadMascotasCita", "0");
    }

    private String turno(int minuto) {
        return CalendarioVisitas.ahora().with(TemporalAdjusters.next(DayOfWeek.SATURDAY)).withHour(10).withMinute(minuto)
                .withSecond(0).withNano(0).toString();
    }

    private MockHttpServletRequestBuilder vigencia(Usuario titular, Inmueble inmueble, String accion) {
        return post("/inmuebles/vigencia").with(como(titular)).with(csrf()).param("idInmueble", inmueble.getIdInmueble().toString())
                .param("versionInmueble", inmueble.getVersion().toString()).param("operacion", accion);
    }

    private Inmueble buscar(Inmueble inmueble) { return inmuebles.findById(inmueble.getIdInmueble()).orElseThrow(); }

    private String pagina(MockHttpServletRequestBuilder solicitud) throws Exception {
        return navegador.perform(solicitud).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
