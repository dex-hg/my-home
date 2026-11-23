package pe.utp.myhome;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CorreccionAnunciosWebTest extends PruebasBackendBase {
    @Autowired private ServicioInmuebles servicio;
    private Usuario propietario;
    private Usuario administrador;
    private Usuario ajeno;
    private Inmueble inmueble;

    @BeforeEach
    void prepararReenvioWeb() {
        propietario = cuenta("Propietario del anuncio corregido", "PROPIETARIO");
        administrador = cuenta("Revisor del anuncio corregido", "ADMIN");
        ajeno = cuenta("Propietario ajeno", "PROPIETARIO");
        inmueble = propiedad(propietario);
        actuarComo(administrador);
        servicio.rechazar(inmueble.getIdInmueble(), "<script>alert('privado')</script> Corrige el código.");
        inmueble = inmuebles.findById(inmueble.getIdInmueble()).orElseThrow();
    }

    @Test
    void precargaElFormularioConDatosActualesYEnviaElMismoInmueble() throws Exception {
        String html = pagina(get("/").param("vista", "publicar").param("editar", inmueble.getIdInmueble().toString()), propietario);
        assertThat(html).contains("Corregir anuncio rechazado", "Guardar corrección y reenviar", "action=\"/inmuebles/reenviar\"",
                "value=\"" + inmueble.getTitulo() + "\"", "name=\"versionInmueble\"", "enctype=\"multipart/form-data\"",
                "Adjuntar PDF (opcional)", "Añadir fotografías")
                .doesNotContain("<script>alert('privado')</script>", "Imagen referencial");
        navegador.perform(reenvio()).andExpect(redirectedUrl("/?vista=publicar"))
                .andExpect(flash().attribute("mensajeExito", "Corrección enviada a revisión. Las visitas canceladas conservan su estado."));
        assertThat(inmuebles.count()).isEqualTo(1);
        assertThat(inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getSelloVerificacion()).isEqualTo("PENDIENTE DE VALIDACIÓN");
        assertThat(pagina(get("/").param("vista", "publicar"), propietario)).doesNotContain("Corregir y reenviar");
    }

    @Test
    void correccionEHistorialSonPrivadosYNoSeModificanPorGet() throws Exception {
        navegador.perform(get("/").param("vista", "historial-anuncio").param("inmueble", inmueble.getIdInmueble().toString()))
                .andExpect(redirectedUrl("/?vista=login"));
        navegador.perform(get("/").param("vista", "publicar").param("editar", inmueble.getIdInmueble().toString()).with(como(ajeno)))
                .andExpect(status().isNotFound());
        navegador.perform(get("/").param("vista", "historial-anuncio").param("inmueble", inmueble.getIdInmueble().toString()).with(como(ajeno)))
                .andExpect(status().isNotFound());
        navegador.perform(get("/inmuebles/reenviar").with(como(propietario))).andExpect(status().isForbidden());
        assertThat(movimientos.count()).isEqualTo(1);
        assertThat(inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getSelloVerificacion()).isEqualTo("RECHAZADO");
    }

    @Test
    void historialEscapaElMotivoYPermiteAccesoAlRevisor() throws Exception {
        for (Usuario cuenta : new Usuario[]{propietario, administrador}) {
            String html = pagina(get("/").param("vista", "historial-anuncio").param("inmueble", inmueble.getIdInmueble().toString()), cuenta);
            assertThat(html).contains("Historial del anuncio", "Anuncio rechazado", "Revisor del anuncio corregido", "noindex, nofollow",
                    "&lt;script&gt;").doesNotContain("<script>alert('privado')</script>");
        }
        String catalogo = pagina(get("/").param("vista", "buscar"), ajeno);
        assertThat(catalogo).doesNotContain("Corrige el código", "historial-anuncio");
    }

    @Test
    void erroresDeValidacionConservanElFormularioYConflictosPidenRevisarloDeNuevo() throws Exception {
        var invalido = reenvio("precioMensualSoles", "-1").accept(MediaType.TEXT_HTML);
        navegador.perform(invalido).andExpect(redirectedUrl("/?vista=publicar&editar=" + inmueble.getIdInmueble()))
                .andExpect(flash().attributeExists("publicacionPrevia", "mensajeError"));
        var noNumerico = reenvio("habitaciones", "texto").accept(MediaType.TEXT_HTML);
        navegador.perform(noNumerico).andExpect(redirectedUrl("/?vista=publicar&editar=" + inmueble.getIdInmueble()))
                .andExpect(flash().attributeExists("publicacionPrevia"));
        navegador.perform(reenvio()).andExpect(status().is3xxRedirection());
        navegador.perform(reenvio().accept(MediaType.TEXT_HTML)).andExpect(redirectedUrl("/?vista=publicar"))
                .andExpect(flash().attributeExists("mensajeError")).andExpect(flash().attributeCount(1));
    }

    @Test
    void corregirUnErrorDeTiposNoActualizaSilenciosamenteLaVersionDelFormulario() throws Exception {
        actuarComo(propietario);
        servicio.reenviar(inmueble.getIdInmueble(), inmueble.getVersion(), pe.utp.myhome.inmuebles.DatosPublicacion.desde(inmueble));
        actuarComo(administrador);
        servicio.rechazar(inmueble.getIdInmueble(), "Una nueva observación después de otra revisión.");
        var respuesta = navegador.perform(reenvio("habitaciones", "texto").accept(MediaType.TEXT_HTML))
                .andExpect(flash().attribute("versionCorreccionPrevia", inmueble.getVersion())).andReturn();
        String html = pagina(get("/").param("vista", "publicar").param("editar", inmueble.getIdInmueble().toString())
                .flashAttrs(respuesta.getFlashMap()), propietario);
        assertThat(html).contains("name=\"versionInmueble\" value=\"" + inmueble.getVersion() + "\"");
        navegador.perform(reenvio()).andExpect(status().isConflict());
        assertThat(inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getSelloVerificacion()).isEqualTo("RECHAZADO");
    }

    @Test
    void csrfCamposAlteradosYVersionDeRevisionSonObligatorios() throws Exception {
        navegador.perform(post("/inmuebles/reenviar").with(como(propietario)).header("Origin", "https://ajeno.invalid")
                .params(datosPublicacion()).param("idInmueble", inmueble.getIdInmueble().toString())
                .param("versionInmueble", inmueble.getVersion().toString())).andExpect(status().isForbidden());
        navegador.perform(reenvio().param("idPropietario", ajeno.getIdUsuario().toString())).andExpect(status().isBadRequest());
        navegador.perform(reenvio().param("titulo", "Valor duplicado")).andExpect(status().isBadRequest());
        navegador.perform(post("/admin/aprobar").with(como(administrador)).with(csrf())
                        .param("idInmueble", inmueble.getIdInmueble().toString())).andExpect(status().isBadRequest());
        navegador.perform(reenvio()).andExpect(status().is3xxRedirection());
        navegador.perform(post("/admin/aprobar").with(como(administrador)).with(csrf())
                        .param("idInmueble", inmueble.getIdInmueble().toString()).param("versionInmueble", inmueble.getVersion().toString()))
                .andExpect(status().isConflict());
    }

    private MockHttpServletRequestBuilder reenvio() {
        return reenvio("titulo", "Departamento ficticio de publicación");
    }

    private MockHttpServletRequestBuilder reenvio(String campo, String valor) {
        var datos = datosPublicacion();
        datos.set(campo, valor);
        return post("/inmuebles/reenviar").with(como(propietario)).with(csrf())
                .params(datos).param("idInmueble", inmueble.getIdInmueble().toString())
                .param("versionInmueble", inmueble.getVersion().toString());
    }

    private String pagina(MockHttpServletRequestBuilder solicitud, Usuario cuenta) throws Exception {
        return navegador.perform(solicitud.with(como(cuenta))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
