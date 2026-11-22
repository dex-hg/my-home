package pe.utp.myhome;

import tools.jackson.databind.json.JsonMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class InmueblesProtegidosTest extends PruebasBackendBase {
    @Test
    void otroPropietarioNoSobrescribeUnInmueble() throws Exception {
        var propietario = cuenta("Propietario original", "PROPIETARIO");
        var otro = cuenta("Otro propietario", "PROPIETARIO");
        var inmueble = propiedad(propietario);
        navegador.perform(post("/publicar").with(como(otro)).header("Origin", "http://localhost")
                .params(datosPublicacion()).param("idInmueble", inmueble.getIdInmueble().toString()))
                .andExpect(status().isBadRequest());
        assertThat(inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getIdPropietario()).isEqualTo(propietario.getIdUsuario());
        assertThat(inmuebles.count()).isEqualTo(1);
    }

    @Test
    void noSePuedeAutoaprobarDesdeLaPublicacion() throws Exception {
        var propietario = cuenta("Propietario nuevo", "PROPIETARIO");
        navegador.perform(post("/publicar").with(como(propietario)).header("Origin", "http://localhost")
                .params(datosPublicacion()).param("selloVerificacion", "PROPIETARIO VERIFICADO"))
                .andExpect(status().isBadRequest());
        assertThat(inmuebles.count()).isZero();
    }

    @Test
    void publicacionDerivaTitularYEstadoDelServidor() throws Exception {
        var propietario = cuenta("Propietario auténtico", "PROPIETARIO");
        navegador.perform(post("/publicar").with(como(propietario)).header("Origin", "http://localhost")
                .params(datosPublicacion()).param("propietarioNombre", "Nombre manipulado"))
                .andExpect(status().is3xxRedirection());
        var inmueble = inmuebles.findAll().get(0);
        assertThat(inmueble.getIdPropietario()).isEqualTo(propietario.getIdUsuario());
        assertThat(inmueble.getPropietarioNombre()).isEqualTo(propietario.getNombreCompleto());
        assertThat(inmueble.getSelloVerificacion()).isEqualTo("PENDIENTE DE VALIDACIÓN");
        assertThat(inmueble.getPromedioResenas()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void precioNegativoSeRechazaEnServidor() throws Exception {
        var propietario = cuenta("Propietario de prueba", "PROPIETARIO");
        var datos = datosPublicacion();
        datos.set("precioMensualSoles", "-100");
        navegador.perform(post("/publicar").with(como(propietario)).header("Origin", "http://localhost").params(datos))
                .andExpect(status().isBadRequest());
        assertThat(inmuebles.count()).isZero();
    }

    @Test
    void dineroConMasDeDosDecimalesNoSeRedondeaSilenciosamente() throws Exception {
        var propietario = cuenta("Propietario de prueba", "PROPIETARIO");
        var datos = datosPublicacion();
        datos.set("precioMensualSoles", "999.999");
        navegador.perform(post("/publicar").with(como(propietario)).header("Origin", "http://localhost").params(datos))
                .andExpect(status().isBadRequest());
        assertThat(inmuebles.count()).isZero();
    }

    @Test
    void propietarioNoPuedeAprobarAnuncios() throws Exception {
        var propietario = cuenta("Propietario de prueba", "PROPIETARIO");
        var inmueble = propiedad(propietario);
        navegador.perform(post("/admin/aprobar").with(como(propietario)).header("Origin", "http://localhost")
                .param("idInmueble", inmueble.getIdInmueble().toString()).param("sello", "REPRESENTANTE AUTORIZADO"))
                .andExpect(status().isForbidden());
    }

    @Test
    void administradorIngresaYUsaElTokenDelPanelParaCambiarElEstadoDelAnuncio() throws Exception {
        var administrador = cuenta("Administrador de prueba", "ADMIN");
        var propietario = cuenta("Propietario de prueba", "PROPIETARIO");
        var inmueble = propiedad(propietario);
        inmueble.setSelloVerificacion("PENDIENTE DE VALIDACIÓN");
        inmuebles.saveAndFlush(inmueble);
        String identificador = inmueble.getIdInmueble().toString();

        var ingreso = navegador.perform(post("/login").header("Origin", "http://localhost")
                        .param("correo", administrador.getCorreo()).param("password", CLAVE))
                .andExpect(redirectedUrl("/?vista=admin")).andReturn();
        var sesion = (MockHttpSession) ingreso.getRequest().getSession(false);
        String html = navegador.perform(get("/?vista=admin").session(sesion))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(html).contains("Aprobar anuncio", "Motivo del rechazo", "data-bs-target=\"#rechazoAnuncio\"")
                .doesNotContain("name=\"sello\"", ">SUNARP</button>", ">Carta poder</button>");
        String tokenAprobar = tokenFormulario(html, "/admin/aprobar");

        navegador.perform(post("/admin/aprobar").session(sesion).accept(MediaType.TEXT_HTML)
                        .param("_csrf", tokenAprobar).param("idInmueble", identificador)
                        .param("versionInmueble", inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getVersion().toString()))
                .andExpect(redirectedUrl("/?vista=admin"))
                .andExpect(flash().attribute("mensajeExito", "Anuncio aprobado. Ya puede recibir visitas."));
        var aprobado = inmuebles.findById(inmueble.getIdInmueble()).orElseThrow();
        assertThat(aprobado.getSelloVerificacion()).isEqualTo("APROBADO");
        assertThat(aprobado.getIdRevisor()).isEqualTo(administrador.getIdUsuario());
        assertThat(new pe.utp.myhome.inmuebles.DatosInmuebleVista(aprobado).isVisitable()).isTrue();
        assertThat(inmuebles.listarPublicos()).extracting(pe.utp.myhome.inmuebles.Inmueble::getIdInmueble)
                .contains(aprobado.getIdInmueble());

        String panelAprobado = navegador.perform(get("/?vista=admin").session(sesion))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(panelAprobado).contains("Anuncio aprobado. Ya puede recibir visitas.");
        String tokenRechazar = tokenFormulario(panelAprobado, "/admin/rechazar");
        navegador.perform(post("/admin/rechazar").session(sesion).accept(MediaType.TEXT_HTML)
                        .param("_csrf", tokenRechazar).param("idInmueble", identificador)
                        .param("versionInmueble", inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getVersion().toString()).param("motivo", "No"))
                .andExpect(redirectedUrl("/?vista=admin"))
                .andExpect(flash().attribute("rechazoPrevio", Map.of("idInmueble", inmueble.getIdInmueble(), "motivo", "No")));
        String panelReintento = navegador.perform(get("/?vista=admin").session(sesion))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(panelReintento).contains("data-rechazo-previo=\"" + identificador + "\"");
        assertThat(inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getSelloVerificacion()).isEqualTo("APROBADO");

        String motivo = "<b>El código no coincide con el inmueble.</b>";
        navegador.perform(post("/admin/rechazar").session(sesion).accept(MediaType.TEXT_HTML)
                        .param("_csrf", tokenRechazar).param("idInmueble", identificador)
                        .param("versionInmueble", inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getVersion().toString()).param("motivo", "  " + motivo + "  "))
                .andExpect(redirectedUrl("/?vista=admin"));
        var rechazado = inmuebles.findById(inmueble.getIdInmueble()).orElseThrow();
        assertThat(rechazado.getSelloVerificacion()).isEqualTo("RECHAZADO");
        assertThat(rechazado.getMotivoRechazo()).isEqualTo(motivo);
        assertThat(inmuebles.listarPublicos()).isEmpty();
        navegador.perform(post("/admin/rechazar").session(sesion)
                        .param("_csrf", tokenRechazar).param("idInmueble", identificador)
                        .param("versionInmueble", inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getVersion().toString()).param("motivo", motivo))
                .andExpect(redirectedUrl("/?vista=admin"));
        navegador.perform(post("/admin/rechazar").session(sesion)
                        .param("_csrf", tokenRechazar).param("idInmueble", identificador)
                        .param("versionInmueble", inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getVersion().toString()).param("motivo", "Otro motivo distinto"))
                .andExpect(status().isConflict());
        assertThat(inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getMotivoRechazo()).isEqualTo(motivo);
        String panelPropietario = navegador.perform(get("/?vista=publicar").with(como(propietario)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(panelPropietario).contains("Motivo del rechazo", "&lt;b&gt;El código no coincide con el inmueble.&lt;/b&gt;")
                .doesNotContain(motivo);

        navegador.perform(post("/admin/aprobar").session(sesion).accept(MediaType.TEXT_HTML)
                        .param("_csrf", tokenAprobar).param("idInmueble", identificador)
                        .param("versionInmueble", inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getVersion().toString()))
                .andExpect(redirectedUrl("/?vista=admin"));
        assertThat(inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getMotivoRechazo()).isNull();
    }

    private String tokenFormulario(String html, String ruta) {
        var formulario = Pattern.compile("<form[^>]*action=\"" + ruta + "\"[^>]*>(.*?)</form>", Pattern.DOTALL)
                .matcher(html);
        assertThat(formulario.find()).isTrue();
        var token = Pattern.compile("name=\"_csrf\"\\s+value=\"([^\"]+)\"").matcher(formulario.group(1));
        assertThat(token.find()).isTrue();
        return token.group(1);
    }

    @Test
    void selloArbitrarioNoSeAceptaInclusoComoAdministrador() throws Exception {
        var propietario = cuenta("Propietario de prueba", "PROPIETARIO");
        var administrador = cuenta("Administrador de prueba", "ADMIN");
        var inmueble = propiedad(propietario);
        navegador.perform(post("/admin/aprobar").with(como(administrador)).header("Origin", "http://localhost")
                .param("idInmueble", inmueble.getIdInmueble().toString()).param("versionInmueble", inmueble.getVersion().toString()).param("sello", "SELLO INVENTADO"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void mapaProtegeElBloqueDeScriptYNoSerializaCamposPrivados() throws Exception {
        var propietario = cuenta("Propietario de prueba", "PROPIETARIO");
        var inmueble = propiedad(propietario);
        String titulo = "</script><img src=x onerror=alert(1)>";
        inmueble.setTitulo(titulo);
        inmueble.setMotivoRechazo("Motivo privado de pruebas");
        inmueble.setZonaSjl("Bayóvar");
        inmuebles.saveAndFlush(inmueble);
        String pagina = navegador.perform(get("/?vista=buscar&modo=mapa"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var coincidencia = Pattern.compile("id=\"datosMapa\"[^>]*>\\s*(\\[.*?])\\s*</script>", Pattern.DOTALL).matcher(pagina);
        assertThat(coincidencia.find()).isTrue();
        var datos = JsonMapper.builder().build().readTree(coincidencia.group(1)).get(0);
        assertThat(coincidencia.group(1)).doesNotContain("</script>", "Motivo privado de pruebas");
        assertThat(datos.get("titulo").asString()).isEqualTo(titulo);
        assertThat(datos.get("zonaSjl").asString()).isEqualTo("Bayóvar");
        assertThat(datos.has("codigoDocumento")).isFalse();
        assertThat(datos.has("idPropietario")).isFalse();
        assertThat(datos.has("direccionReferencia")).isFalse();
        assertThat(datos.has("motivoRechazo")).isFalse();
    }

    @Test
    void catalogoPublicoOcultaAnunciosPendientesYTodoSuSustento() throws Exception {
        var inmueble = propiedad(cuenta("Propietario", "PROPIETARIO"));
        inmueble.setSelloVerificacion("PENDIENTE DE VALIDACIÓN");
        inmuebles.saveAndFlush(inmueble);
        String html = navegador.perform(get("/?vista=buscar")).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(html).contains("Aún no hay inmuebles publicados")
                .doesNotContain(inmueble.getTitulo(), inmueble.getCodigoDocumento(), "1x1");
        String verificados = navegador.perform(get("/?vista=buscar").param("soloVerificados", "true"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(verificados).doesNotContain(inmueble.getTitulo());
    }

    @Test
    void publicacionRechazaUnPerfilSinHijosConCapacidadPositiva() throws Exception {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var datos = datosPublicacion();
        datos.set("perfilFamiliar", "Pareja o persona sola");
        navegador.perform(post("/publicar").with(como(propietario)).header("Origin", "http://localhost").params(datos))
                .andExpect(status().isBadRequest());
        assertThat(inmuebles.count()).isZero();
    }

    @Test
    void panelDePublicacionSoloIncluyeInmueblesPropios() throws Exception {
        var propietario = cuenta("Primer propietario", "PROPIETARIO");
        var otro = cuenta("Segundo propietario", "PROPIETARIO");
        var propio = propiedad(propietario);
        var ajeno = propiedad(otro);
        var modelo = navegador.perform(get("/?vista=publicar").with(como(propietario)))
                .andExpect(status().isOk()).andReturn().getModelAndView().getModel();
        @SuppressWarnings("unchecked")
        var visibles = (java.util.List<pe.utp.myhome.inmuebles.DatosInmuebleVista>) modelo.get("todosInmuebles");
        assertThat(visibles).extracting(pe.utp.myhome.inmuebles.DatosInmuebleVista::getIdInmueble)
                .containsExactly(propio.getIdInmueble()).doesNotContain(ajeno.getIdInmueble());
    }

    @Test
    void conciliarTitularHeredadoNoConservaUnaAprobacionSinNuevaRevision() throws Exception {
        var propietario = cuenta("Propietario conciliado", "PROPIETARIO");
        var administrador = cuenta("Administrador", "ADMIN");
        var inmueble = propiedad(propietario);
        inmueble.setIdPropietario(null);
        inmuebles.saveAndFlush(inmueble);
        var anuncio = inmuebles.findById(inmueble.getIdInmueble()).orElseThrow();
        String identificador = anuncio.getIdInmueble().toString();
        String cuenta = propietario.getIdUsuario().toString();
        String pagina = navegador.perform(get("/?vista=admin&estado=todos").with(como(administrador)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(pagina).contains("data-confirmar=\"Asignar propietario\"", propietario.getCorreo());
        navegador.perform(post("/admin/inmuebles/asignar").with(como(administrador)).header("Origin", "http://localhost")
                .param("idInmueble", identificador).param("idPropietario", cuenta)
                .param("versionInmueble", Long.toString(anuncio.getVersion() + 1)))
                .andExpect(status().isConflict());
        assertThat(inmuebles.findById(anuncio.getIdInmueble()).orElseThrow().getIdPropietario()).isNull();
        navegador.perform(post("/admin/inmuebles/asignar").with(como(administrador)).header("Origin", "http://localhost")
                .param("idInmueble", identificador).param("idPropietario", cuenta).param("versionInmueble", anuncio.getVersion().toString()))
                .andExpect(status().is3xxRedirection());
        var conciliado = inmuebles.findById(inmueble.getIdInmueble()).orElseThrow();
        assertThat(conciliado.getIdPropietario()).isEqualTo(propietario.getIdUsuario());
        assertThat(conciliado.getSelloVerificacion()).isEqualTo("PENDIENTE DE VALIDACIÓN");
    }

    @Test
    void estadoHeredadoDesconocidoNoSeInterpretaComoPublicacionAprobada() throws Exception {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var inmueble = propiedad(propietario);
        inmueble.setSelloVerificacion("SELLO INVENTADO");
        inmuebles.saveAndFlush(inmueble);
        var modelo = navegador.perform(get("/?vista=buscar"))
                .andExpect(status().isOk()).andReturn().getModelAndView().getModel();
        assertThat((java.util.List<?>) modelo.get("inmuebles")).isEmpty();
        assertThat(inmuebles.count()).isEqualTo(1);
    }
}
