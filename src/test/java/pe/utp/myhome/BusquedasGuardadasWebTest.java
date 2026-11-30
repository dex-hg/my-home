package pe.utp.myhome;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class BusquedasGuardadasWebTest extends PruebasBackendBase {
    @Test
    void ofreceAlertasEnResultadosVaciosYEvitaDuplicarlasAlCambiarLaVista() throws Exception {
        var cuenta = cuenta("Persona que activa una alerta", "INQUILINO");
        var ruta = "/?vista=buscar&zona=Campoy&presupuestoMax=900";
        var editor = ruta + "&alerta=true";
        assertThat(pagina(get(editor))).contains("Iniciar sesión para crear la alerta", "Campoy", "alerta%3Dtrue");
        assertThat(pagina(get(editor).with(como(cuenta)))).contains("Crear alerta", "Guardar sin alertas", "Hasta S/ 900");

        navegador.perform(guardar(cuenta, ruta).param("desdeCatalogo", "true").param("alertas", "true"))
                .andExpect(redirectedUrl("/?vista=busquedas")).andExpect(flash().attribute("mensajeExito", "Alerta creada."));
        navegador.perform(guardar(cuenta, ruta + "&orden=precio-asc&modo=mapa").param("desdeCatalogo", "true"))
                .andExpect(redirectedUrl("/?vista=busquedas")).andExpect(flash().attributeExists("mensajeBusquedaExistente"));
        assertThat(consultas.queryForObject("SELECT count(*) FROM busquedas_guardadas", Long.class)).isEqualTo(1L);
        assertThat(pagina(get(editor).with(como(cuenta)))).contains("Ya guardaste estos filtros", "Gestionar búsqueda guardada");
        assertThat(pagina(get("/?vista=busquedas").with(como(cuenta)))).contains("Alertas activadas");
    }

    @Test
    void reabreYEditaLosFiltrosGuardadosConAccesoSoloDeLaCuenta() throws Exception {
        var inquilino = cuenta("Persona que guarda", "INQUILINO");
        var otra = cuenta("Otra persona", "INQUILINO");
        var propietario = cuenta("Titular de anuncios", "PROPIETARIO");
        cerca(propietario, "Anuncio cercano", true);
        cerca(propietario, "Anuncio sin punto público", false);
        var ruta = "/?vista=buscar&zona=Bay%C3%B3var&presupuestoMax=1100&habitaciones=2&estacion=BAYOVAR&radio=400&modo=mapa";
        navegador.perform(guardar(inquilino, ruta).param("alertas", "true"))
                .andExpect(redirectedUrl("/?vista=busquedas"));
        Long id = consultas.queryForObject("SELECT id_busqueda FROM busquedas_guardadas", Long.class);
        var lista = pagina(get("/").param("vista", "busquedas").with(como(inquilino)));
        assertThat(lista).contains("Mi búsqueda", "Bayóvar", "Alertas activadas", "radio=400");
        assertThat(pagina(get("/").param("vista", "busquedas").with(como(otra)))).doesNotContain("Mi búsqueda");
        navegador.perform(get("/").param("vista", "buscar").param("editarBusqueda", id.toString()).with(como(otra)))
                .andExpect(status().isNotFound());
        navegador.perform(post("/busquedas/alertas").with(como(otra)).with(csrf())
                .param("idBusqueda", id.toString()).param("alertas", "false")).andExpect(status().isNotFound());

        String portada = pagina(get(java.net.URI.create(ruta + "&editarBusqueda=" + id)).with(como(inquilino)));
        assertThat(portada).contains("Actualizar búsqueda", "Anuncio cercano", "name=\"editarBusqueda\"")
                .doesNotContain("Anuncio sin punto público");
        navegador.perform(guardar(inquilino, "/?vista=buscar&zona=Campoy")
                .param("idBusqueda", id.toString()).param("versionBusqueda", "0")).andExpect(redirectedUrl("/?vista=busquedas"));
        var actualizada = pagina(get("/").param("vista", "busquedas").with(como(inquilino)));
        assertThat(actualizada).contains("zona=Campoy", "Alertas desactivadas").doesNotContain("radio=400");
        navegador.perform(guardar(inquilino, ruta).param("idBusqueda", id.toString()).param("versionBusqueda", "0"))
                .andExpect(status().isConflict());
        navegador.perform(guardar(inquilino, "//example.invalid/?vista=buscar")).andExpect(status().isBadRequest());
        navegador.perform(post("/busquedas/eliminar").with(como(inquilino)).header("Origin", "http://localhost")
                .param("idBusqueda", id.toString())).andExpect(status().isForbidden());
    }

    @Test
    void aplicaElMismoRadioEnListaYMapaConCoordenadasConfirmadas() throws Exception {
        var propietario = cuenta("Titular de puntos", "PROPIETARIO");
        var incluido = cerca(propietario, "Vivienda a pocos metros", true);
        cerca(propietario, "Punto por confirmar", false);
        var lejos = propiedad(propietario);
        lejos.setTitulo("Demasiado lejos");
        inmuebles.saveAndFlush(lejos);
        String lista = pagina(get("/").param("vista", "buscar").param("estacion", "BAYOVAR").param("radio", "300"));
        assertThat(lista).contains("1 inmueble", incluido.getTitulo(), "m en línea recta a Bayóvar")
                .doesNotContain("Punto por confirmar", "Demasiado lejos");
        String mapa = pagina(get("/").param("vista", "buscar").param("estacion", "BAYOVAR").param("radio", "300").param("modo", "mapa"));
        assertThat(mapa).contains("1 de 1 inmuebles", incluido.getTitulo(), "\"distanciaEstacionMetros\"")
                .doesNotContain("Punto por confirmar", "Demasiado lejos");
        navegador.perform(get("/").param("vista", "buscar").param("estacion", "BAYOVAR").param("radio", "99"))
                .andExpect(status().isBadRequest());
        navegador.perform(get("/").param("vista", "buscar").param("estacion", "NO_EXISTE"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void elComparadorMuestraCostosPendientesYRetiraLosDatosDeAnunciosNoPublicos() throws Exception {
        var propietario = cuenta("Titular para comparar", "PROPIETARIO");
        var inquilino = cuenta("Persona que compara", "INQUILINO");
        var ajeno = cuenta("Otra persona", "INQUILINO");
        var primera = cerca(propietario, "Vivienda disponible", true);
        var segunda = cerca(propietario, "Título guardado del anuncio", true);
        for (var anuncio : new Inmueble[]{primera, segunda}) {
            navegador.perform(post("/favoritos/cambiar").with(como(inquilino)).with(csrf())
                    .param("idInmueble", anuncio.getIdInmueble().toString()).param("guardar", "true"))
                    .andExpect(redirectedUrl("/?vista=favoritos"));
        }
        assertThat(pagina(get("/").param("vista", "favoritos").with(como(inquilino)))).contains("Comparar anuncios");
        assertThat(pagina(get("/").param("vista", "comparar").with(como(inquilino))))
                .contains("data-comparacion-favoritos", "/js/comparacion.js", "Selecciona hasta tres favoritos distintos");
        segunda.setTitulo("Detalle retirado de la publicación");
        segunda.setPrecioMensualSoles(new BigDecimal("7432"));
        segunda.marcarAlquilado();
        inmuebles.saveAndFlush(segunda);
        String[] seleccion = {primera.getIdInmueble().toString(), segunda.getIdInmueble().toString(), ""};
        var comparacion = pagina(get("/").param("vista", "comparar").param("comparar", seleccion).with(como(inquilino)));
        assertThat(comparacion).contains("Vivienda disponible", "Costo mensual fijo", "Desembolso inicial", "Por confirmar",
                "Título guardado del anuncio", "No disponible", "Convivencia").doesNotContain("Detalle retirado", "7,432");
        navegador.perform(get("/").param("vista", "comparar").param("comparar", seleccion).with(como(ajeno)))
                .andExpect(status().isNotFound());
        String repetido = primera.getIdInmueble().toString();
        navegador.perform(get("/").param("vista", "comparar").param("comparar", repetido, repetido, repetido)
                .with(como(inquilino))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Selecciona hasta tres anuncios distintos."));
        navegador.perform(get("/").param("vista", "comparar").param("comparar", "1", "2", "3", "4").with(como(inquilino)))
                .andExpect(status().isBadRequest());
    }

    private MockHttpServletRequestBuilder guardar(Usuario cuenta, String ruta) {
        return post("/busquedas/guardar").with(como(cuenta)).with(csrf()).param("nombre", "Mi búsqueda").param("ruta", ruta);
    }

    private Inmueble cerca(Usuario propietario, String nombre, boolean confirmada) {
        var anuncio = propiedad(propietario);
        anuncio.setTitulo(nombre);
        anuncio.setZonaSjl("Bayóvar");
        anuncio.setLatitud(confirmada ? -11.9600 : null);
        anuncio.setLongitud(confirmada ? -76.9875 : null);
        anuncio.setUbicacionConfirmada(confirmada);
        return inmuebles.saveAndFlush(anuncio);
    }

    private String pagina(MockHttpServletRequestBuilder solicitud) throws Exception {
        return navegador.perform(solicitud).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
