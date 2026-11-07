package pe.utp.myhome;

import tools.jackson.databind.json.JsonMapper;
import java.math.BigDecimal;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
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
    void selloArbitrarioNoSeAceptaInclusoComoAdministrador() throws Exception {
        var propietario = cuenta("Propietario de prueba", "PROPIETARIO");
        var administrador = cuenta("Administrador de prueba", "ADMIN");
        var inmueble = propiedad(propietario);
        navegador.perform(post("/admin/aprobar").with(como(administrador)).header("Origin", "http://localhost")
                .param("idInmueble", inmueble.getIdInmueble().toString()).param("sello", "SELLO INVENTADO"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void mapaProtegeElBloqueDeScriptYNoSerializaCamposPrivados() throws Exception {
        var propietario = cuenta("Propietario de prueba", "PROPIETARIO");
        var inmueble = propiedad(propietario);
        String titulo = "</script><img src=x onerror=alert(1)>";
        inmueble.setTitulo(titulo);
        inmueble.setZonaSjl("Bayóvar");
        inmuebles.saveAndFlush(inmueble);
        String pagina = navegador.perform(get("/?vista=buscar&modo=mapa"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var coincidencia = Pattern.compile("id=\"datosMapa\"[^>]*>\\s*(\\[.*?])\\s*</script>", Pattern.DOTALL).matcher(pagina);
        assertThat(coincidencia.find()).isTrue();
        var datos = JsonMapper.builder().build().readTree(coincidencia.group(1)).get(0);
        assertThat(coincidencia.group(1)).doesNotContain("</script>");
        assertThat(datos.get("titulo").asString()).isEqualTo(titulo);
        assertThat(datos.get("zonaSjl").asString()).isEqualTo("Bayóvar");
        assertThat(datos.has("codigoDocumento")).isFalse();
        assertThat(datos.has("idPropietario")).isFalse();
        assertThat(datos.has("direccionReferencia")).isFalse();
    }

    @Test
    void catalogoPublicoOcultaSustentoInclusoDeUnAnuncioPendiente() throws Exception {
        var inmueble = propiedad(cuenta("Propietario", "PROPIETARIO"));
        inmueble.setSelloVerificacion("PENDIENTE DE VALIDACIÓN");
        inmuebles.saveAndFlush(inmueble);
        String html = navegador.perform(get("/?vista=buscar")).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(html).contains(inmueble.getTitulo(), "Pendiente de validación")
                .doesNotContain(inmueble.getCodigoDocumento(), "1x1");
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
        navegador.perform(post("/admin/inmuebles/asignar").with(como(administrador)).header("Origin", "http://localhost")
                .param("idInmueble", inmueble.getIdInmueble().toString()).param("idPropietario", propietario.getIdUsuario().toString()))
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
