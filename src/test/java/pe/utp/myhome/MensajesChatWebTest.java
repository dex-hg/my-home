package pe.utp.myhome;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.utp.myhome.alquileres.ServicioAlquileres;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.mensajes.ServicioChat;
import pe.utp.myhome.notificaciones.TipoNotificacion;
import pe.utp.myhome.visitas.CalendarioVisitas;
import pe.utp.myhome.visitas.DatosReserva;
import pe.utp.myhome.visitas.ServicioVisitas;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MensajesChatWebTest extends PruebasBackendBase {
    @Autowired private ServicioChat chat;
    @Autowired private ServicioVisitas visitas;
    @Autowired private ServicioAlquileres alquileres;
    private Usuario propietario;
    private Usuario inquilino;
    private Usuario ajeno;
    private Usuario administrador;
    private Inmueble inmueble;

    @BeforeEach
    void prepararChat() {
        propietario = cuenta("Propietario de prueba", "PROPIETARIO");
        inquilino = cuenta("Inquilino de prueba", "INQUILINO");
        ajeno = cuenta("Cuenta ajena", "INQUILINO");
        administrador = cuenta("Moderador de prueba", "ADMIN");
        inmueble = propiedad(propietario);
    }

    @Test
    void iniciaDesdeElAnuncioYProtegeConversacionesYAvisos() throws Exception {
        var ficha = navegador.perform(get("/?vista=buscar&inmueble=" + inmueble.getIdInmueble()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(ficha).contains("Contactar", "accion%3Dchat");
        navegador.perform(get("/?vista=buscar&accion=chat&inmueble=" + inmueble.getIdInmueble()))
                .andExpect(status().isOk());
        navegador.perform(get("/?vista=buscar&accion=chat&inmueble=" + inmueble.getIdInmueble()).with(como(inquilino)))
                .andExpect(redirectedUrl(ServicioChat.rutaInicio(inmueble.getIdInmueble())));
        assertThat(pagina(ServicioChat.rutaInicio(inmueble.getIdInmueble()), inquilino))
                .contains("Conversa con respeto", "Tu mensaje", "Agendar visita");
        assertThat(total("conversaciones_chat")).isZero();
        navegador.perform(get(ServicioChat.rutaInicio(inmueble.getIdInmueble())).with(como(propietario)))
                .andExpect(status().isNotFound());
        navegador.perform(formulario("/mensajes/enviar", inquilino)
                .param("inmueble", inmueble.getIdInmueble().toString()).param("contenido", "¿El precio incluye <b>agua</b>?"))
                .andExpect(status().is3xxRedirection());
        Long hilo = consultas.queryForObject("SELECT id_conversacion FROM conversaciones_chat", Long.class);
        assertThat(pagina(ServicioChat.ruta(null), propietario)).contains(inquilino.getNombreCompleto(), "Sin leer");
        var aviso = notificaciones.findAll().getFirst();
        assertThat(aviso.getTipo()).isEqualTo(TipoNotificacion.MENSAJE_CHAT);
        navegador.perform(get(aviso.getDestino()).with(como(propietario))).andExpect(redirectedUrl(ServicioChat.ruta(hilo)));
        assertThat(pagina(ServicioChat.ruta(hilo), propietario))
                .contains("&lt;b&gt;agua&lt;/b&gt;", "Reportar", "Ver agenda", "data-chat-token")
                .doesNotContain("<b>agua</b>", inquilino.getDni(), inquilino.getCorreo());
        String fragmento = "/mensajes/" + hilo + "/hilo";
        assertThat(pagina(fragmento, propietario)).contains("Reportar");
        navegador.perform(post(fragmento).with(como(propietario))).andExpect(status().isForbidden());
        navegador.perform(formulario(fragmento, ajeno)).andExpect(status().isNotFound());
        assertThat(notificaciones.findById(aviso.getIdNotificacion()).orElseThrow().isLeida()).isFalse();
        navegador.perform(formulario(fragmento, propietario).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.mensajes[0].id").isString())
                .andExpect(jsonPath("$.mensajes[0].contenido").value("¿El precio incluye <b>agua</b>?"))
                .andExpect(jsonPath("$.contraparte").doesNotExist());
        assertThat(notificaciones.findById(aviso.getIdNotificacion()).orElseThrow().isLeida()).isTrue();
        navegador.perform(formulario("/mensajes/enviar", propietario).param("conversacion", hilo.toString())
                .param("contenido", "Sí, está incluida.")).andExpect(redirectedUrl(ServicioChat.ruta(hilo)));
        assertThat(pagina("/mensajes/" + hilo + "/hilo", inquilino)).contains("Sí, está incluida.", "Reportar");
        assertThat(pagina(ServicioChat.ruta(null), ajeno)).doesNotContain(inquilino.getNombreCompleto(), inmueble.getTitulo());
        navegador.perform(get(ServicioChat.ruta(hilo)).with(como(ajeno))).andExpect(status().isNotFound());
        navegador.perform(get("/mensajes/" + hilo + "/hilo").with(como(ajeno))).andExpect(status().isNotFound());
        navegador.perform(get(ServicioChat.ruta(hilo)).with(como(administrador))).andExpect(status().isForbidden());
    }

    @Test
    void enviaDesdeElEditorYConservaElRegresoAlCatalogo() throws Exception {
        String origen = "/?vista=buscar&zona=Campoy&modo=mapa";
        var destino = get(ServicioChat.rutaInicio(inmueble.getIdInmueble())).param("regreso", origen).with(como(inquilino));
        String contenido = navegador.perform(destino).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        assertThat(contenido).contains("Volver a resultados", "name=\"regreso\"");
        navegador.perform(formulario("/mensajes/enviar", inquilino).accept(MediaType.APPLICATION_JSON)
                .header("X-MyHome-Chat", "json").param("regreso", origen).param("inmueble", inmueble.getIdInmueble().toString())
                .param("contenido", "¿El alquiler incluye mantenimiento?"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.destino").value(containsString("regreso=")));
        assertThat(total("conversaciones_chat")).isEqualTo(1);
    }

    @Test
    void reportaUnaVezYRetiraElContenidoDeAmbosLados() throws Exception {
        Usuario otroAdministrador = cuenta("Otro moderador", "ADMIN");
        actuarComo(inquilino);
        long hilo = chat.enviar(null, inmueble.getIdInmueble(), "Contenido reportado de prueba");
        chat.enviar(hilo, null, "Contenido privado sin reportar");
        Long mensaje = consultas.queryForObject("SELECT min(id_mensaje) FROM mensajes_chat", Long.class);
        navegador.perform(reporte(inquilino, hilo, mensaje)).andExpect(status().isForbidden());
        navegador.perform(reporte(ajeno, hilo, mensaje)).andExpect(status().isNotFound());
        for (int intento = 0; intento < 2; intento++) {
            navegador.perform(reporte(propietario, hilo, mensaje)).andExpect(redirectedUrl(ServicioChat.ruta(hilo)));
        }
        assertThat(total("reportes_chat")).isEqualTo(1);
        Long idReporte = consultas.queryForObject("SELECT id_reporte FROM reportes_chat", Long.class);
        assertThat(notificaciones.findAll().stream().filter(aviso -> aviso.getTipo() == TipoNotificacion.REPORTE_CHAT)
                .map(aviso -> aviso.getIdDestinatario()).toList())
                .containsExactlyInAnyOrder(administrador.getIdUsuario(), otroAdministrador.getIdUsuario());
        String rutaMesa = "/?vista=admin&seccion=reportes-chat";
        assertThat(pagina(rutaMesa, administrador)).contains("Reportes de mensajes", "Ver reporte");
        String expediente = rutaMesa + "&reporte=" + idReporte;
        navegador.perform(get(expediente).with(como(inquilino))).andExpect(status().isForbidden());
        assertThat(pagina(expediente, administrador))
                .contains("Contenido reportado de prueba", "Retirar mensaje", "Desestimar reporte")
                .doesNotContain("Contenido privado sin reportar");
        assertThat(pagina("/?vista=mensajes&historial=true", inquilino)).contains("En revisión");

        navegador.perform(resolver(propietario, idReporte, "retirar")).andExpect(status().isForbidden());
        navegador.perform(resolver(administrador, idReporte, "retirar")).andExpect(redirectedUrl(expediente));
        for (Usuario participante : new Usuario[]{propietario, inquilino}) {
            assertThat(pagina(ServicioChat.ruta(hilo), participante))
                    .contains("La Mesa retiró este mensaje", "Contenido privado sin reportar")
                    .doesNotContain("Contenido reportado de prueba");
        }
        assertThat(consultas.queryForObject("SELECT contenido FROM mensajes_chat WHERE id_mensaje = ?", String.class, mensaje))
                .isNull();
        assertThat(pagina(expediente, administrador)).contains("Contenido reportado de prueba", "Mensaje retirado");
        assertThat(pagina("/?vista=mensajes&historial=true", inquilino))
                .contains("Mensaje retirado").doesNotContain("Contenido reportado de prueba", propietario.getNombreCompleto());
        assertThat(pagina("/?vista=mensajes&historial=true", ajeno)).doesNotContain("Mensaje retirado");
    }

    @Test
    void desestimarConservaElMensajeYAsientaLaDecision() throws Exception {
        actuarComo(inquilino);
        long hilo = chat.enviar(null, inmueble.getIdInmueble(), "La fecha de mudanza es flexible");
        Long mensaje = consultas.queryForObject("SELECT id_mensaje FROM mensajes_chat", Long.class);
        navegador.perform(reporte(propietario, hilo, mensaje)).andExpect(status().is3xxRedirection());
        Long idReporte = consultas.queryForObject("SELECT id_reporte FROM reportes_chat", Long.class);
        navegador.perform(resolver(administrador, idReporte, "desestimar")).andExpect(status().is3xxRedirection());
        navegador.perform(resolver(administrador, idReporte, "retirar")).andExpect(status().isConflict());
        assertThat(pagina(ServicioChat.ruta(hilo), propietario)).contains("La fecha de mudanza es flexible", "Reportado");
        assertThat(pagina("/?vista=mensajes&historial=true", inquilino)).contains("Reporte desestimado");
    }

    @Test
    void filtraLenguajeOfensivoYDiscursosExplicitosSinEntregarlos() throws Exception {
        for (String texto : new String[]{
                "¡IMBÉCIL!", "Concha, de tu madre.", "Muerte a los judíos.", "Estúpida", "Malparido",
                "1MBÉC1L", "p3nd3j0", "ｐ３ｎｄ３ｊ０", "h1j0-de-put@", "m!3rd4", "m\u200b13rd4",
                "co.ju.do", "p.u.t.4", "p u t a", "p*ta", "m**erda",
                "Concha" + ".".repeat(30) + "de tu madre.", "M4t3n a l0s 1nm1gr4nt3s."}) {
            navegador.perform(formulario("/mensajes/enviar", inquilino).accept(MediaType.TEXT_HTML)
                            .param("inmueble", inmueble.getIdInmueble().toString()).param("contenido", texto))
                    .andExpect(redirectedUrl(ServicioChat.rutaInicio(inmueble.getIdInmueble())))
                    .andExpect(flash().attribute("mensajeError", containsString("Tu mensaje fue bloqueado")))
                    .andExpect(flash().attributeCount(1));
        }
        assertThat(total("mensajes_chat")).isZero();
        assertThat(total("conversaciones_chat")).isZero();
        assertThat(notificaciones.count()).isZero();
        navegador.perform(formulario("/mensajes/enviar", inquilino).param("inmueble", inmueble.getIdInmueble().toString())
                        .param("contenido", "Consulto por dos personas", "Repetido"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void permiteCifrasDireccionesYPalabrasDeUnaConsultaDeAlquiler() throws Exception {
        String[] consultasValidas = {
                "S/ 1,850 al mes. El teléfono de contacto es +51 987 654 321.",
                "Av. Próceres 1150, dpto. 3-B. El área es de 85 m².",
                "¿Puedo usar una computadora? Mi pareja es extranjera.",
                "Vamos a visitar el próximo año. ¿Hay un cono de seguridad en la entrada?",
                "Mi correo es lucia.01@example.invalid.",
                "981880151",
                "Confirmo la visita." + " · ".repeat(390)
        };
        for (String texto : consultasValidas) {
            navegador.perform(formulario("/mensajes/enviar", inquilino)
                            .param("inmueble", inmueble.getIdInmueble().toString()).param("contenido", texto))
                    .andExpect(status().is3xxRedirection());
        }
        assertThat(total("mensajes_chat")).isEqualTo(consultasValidas.length);
        assertThat(total("conversaciones_chat")).isEqualTo(1);
    }

    @Test
    void aplicaUnLimiteCompartidoEntreConversacionesInclusoEnParalelo() throws Exception {
        Inmueble otroInmueble = propiedad(cuenta("Segundo propietario", "PROPIETARIO"));
        actuarComo(inquilino);
        for (int numero = 1; numero <= 9; numero++) {
            chat.enviar(null, inmueble.getIdInmueble(), "Consulta válida " + numero);
        }
        assertThat(total("conversaciones_chat")).isEqualTo(1);
        var listos = new CountDownLatch(2);
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var primero = ejecutor.submit(() -> intentarEnParalelo(inmueble, listos));
            var segundo = ejecutor.submit(() -> intentarEnParalelo(otroInmueble, listos));
            assertThat(new HttpStatus[]{primero.get(15, TimeUnit.SECONDS), segundo.get(15, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(HttpStatus.OK, HttpStatus.TOO_MANY_REQUESTS);
        }
        assertThat(total("mensajes_chat")).isEqualTo(10);
        navegador.perform(formulario("/mensajes/enviar", inquilino).accept(MediaType.TEXT_HTML)
                        .param("inmueble", otroInmueble.getIdInmueble().toString()).param("contenido", "Una nueva consulta"))
                .andExpect(flash().attribute("mensajeError", containsString("10 mensajes por minuto")))
                .andExpect(flash().attribute("borradorChat", "Una nueva consulta"));
        consultas.update("UPDATE mensajes_chat SET enviado_en = ? WHERE id_mensaje = (SELECT min(id_mensaje) FROM mensajes_chat)",
                CalendarioVisitas.ahora().minusSeconds(61));
        actuarComo(inquilino);
        chat.enviar(null, otroInmueble.getIdInmueble(), "Un mensaje al terminar la espera");
        assertThat(total("mensajes_chat")).isEqualTo(11);
    }

    @Test
    void soloLaParejaDelAlquilerConfirmadoPuedeSeguirEscribiendo() throws Exception {
        actuarComo(ajeno);
        long consultaAjena = chat.enviar(null, inmueble.getIdInmueble(), "Me interesa el anuncio");
        actuarComo(inquilino);
        String turno = CalendarioVisitas.ahora().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
                .withHour(10).withMinute(30).withSecond(0).withNano(0).toString();
        var cita = iniciarVisita(visitas.reservar(new DatosReserva(inmueble.getIdInmueble(), "999111222", turno,
                "No", "No", 0, "No", 0)));
        actuarComo(propietario);
        var propuesta = alquileres.proponer(cita.getIdCita(), inmueble.getVersion(), acuerdoDePrueba());
        actuarComo(inquilino);
        alquileres.aceptar(propuesta.getIdPropuesta());
        assertThat(pagina("/?vista=miscitas", inquilino)).contains("Consultar al propietario");
        assertThat(pagina(ServicioChat.rutaInicio(inmueble.getIdInmueble()), inquilino)).contains("Conversa con respeto");
        actuarComo(inquilino);
        long confirmado = chat.enviar(null, inmueble.getIdInmueble(), "Coordinemos la entrega de llaves");
        assertThat(pagina(ServicioChat.ruta(confirmado), propietario)).contains("Coordinemos la entrega de llaves");
        assertThat(pagina(ServicioChat.ruta(consultaAjena), ajeno)).contains("disponible para consulta");
        navegador.perform(formulario("/mensajes/enviar", ajeno).param("conversacion", Long.toString(consultaAjena))
                        .param("contenido", "Otra consulta")).andExpect(status().isConflict());
    }

    private HttpStatus intentarEnParalelo(Inmueble destino, CountDownLatch listos) throws InterruptedException {
        actuarComo(inquilino);
        try {
            listos.countDown();
            if (!listos.await(5, TimeUnit.SECONDS)) { throw new IllegalStateException("Los envíos no llegaron al mismo tiempo."); }
            chat.enviar(null, destino.getIdInmueble(), "Consulta simultánea");
            return HttpStatus.OK;
        } catch (ExcepcionOperacion excepcion) {
            return excepcion.getEstado();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private MockHttpServletRequestBuilder formulario(String ruta, Usuario usuario) {
        return post(ruta).with(como(usuario)).with(csrf());
    }

    private MockHttpServletRequestBuilder reporte(Usuario usuario, long hilo, Long mensaje) {
        return formulario("/mensajes/reportar", usuario)
                .param("conversacion", Long.toString(hilo)).param("mensaje", mensaje.toString()).param("motivo", "OTRO");
    }

    private MockHttpServletRequestBuilder resolver(Usuario usuario, Long id, String decision) {
        return formulario("/admin/reportes-chat/resolver", usuario).param("reporte", id.toString()).param("decision", decision);
    }

    private String pagina(String ruta, Usuario usuario) throws Exception {
        return navegador.perform(get(ruta).with(como(usuario))).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private Long total(String tabla) { return consultas.queryForObject("SELECT count(*) FROM " + tabla, Long.class); }
}
