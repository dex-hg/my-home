package pe.utp.myhome;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

class NavegacionCatalogoTest extends PruebasBackendBase {
    @Test
    void cadaRolRetomaSuEspacioAlAbrirElInicioOElAcceso() throws Exception {
        for (String rol : new String[]{"INQUILINO", "PROPIETARIO", "ADMIN", "REPRESENTANTE"}) {
            var usuario = cuenta("Cuenta " + rol, rol);
            String destino = switch (rol) {
                case "ADMIN" -> "/?vista=admin";
                case "REPRESENTANTE" -> "/?vista=buscar";
                default -> "/?vista=panel";
            };
            for (String entrada : new String[]{"/", "/?vista=inicio", "/?vista=login", "/?vista=registro"}) {
                navegador.perform(get(entrada).with(como(usuario))).andExpect(redirectedUrl(destino));
            }
        }
        navegador.perform(get("/")).andExpect(status().isOk());
    }

    @Test
    void laPortadaOfreceUnSoloEnlaceInformativoEnLaCabecera() throws Exception {
        String portada = pagina(get("/"));
        String cabecera = portada.substring(portada.indexOf("<header"), portada.indexOf("</header>"));
        assertThat(cabecera).contains("Cómo funciona").doesNotContain("#publicar-en-my-home");
        assertThat(portada).contains("Buscar alquileres", "Publicar un inmueble", "#publicar-en-my-home");
        assertThat(pagina(get("/?vista=nosotros"))).contains("perfil=PROPIETARIO");
    }

    @Test
    void panelSoloEstaDisponibleParaLosRolesCorrespondientes() throws Exception {
        navegador.perform(get("/?vista=panel")).andExpect(redirectedUrl("/?vista=login"));
        navegador.perform(get("/?vista=panel").with(como(cuenta("Administrador", "ADMIN"))))
                .andExpect(redirectedUrl("/?vista=admin"));
        assertThat(pagina(get("/?vista=panel").with(como(cuenta("Visitante", "INQUILINO")))))
                .contains("Panel de inquilino", "Mi panel", "noindex, nofollow").doesNotContain("Nuevo anuncio");
        assertThat(pagina(get("/?vista=panel").with(como(cuenta("Titular", "PROPIETARIO")))))
                .contains("Panel de propietario", "Nuevo anuncio", "vista=publicar&amp;nuevo=true");
    }

    @Test
    void unaSesionActivaRetomaLaBusquedaYElAdministradorPuedeConsultarSusAvisos() throws Exception {
        var usuario = cuenta("Visitante", "INQUILINO");
        String regreso = "/?vista=buscar&zona=Campoy&modo=mapa";
        navegador.perform(get("/?vista=login").param("regreso", regreso).with(como(usuario)))
                .andExpect(redirectedUrl(regreso));
        navegador.perform(get("/?vista=registro").param("regreso", "https://otro.example/").with(como(usuario)))
                .andExpect(redirectedUrl("/?vista=panel"));
        assertThat(pagina(get("/?vista=notificaciones").with(como(cuenta("Administrador", "ADMIN")))))
                .contains("Mis avisos", "Notificaciones");
    }

    @Test
    void listaYMapaConservanLaBusquedaAlAbrirUnaFicha() throws Exception {
        var propietario = cuenta("Propietario de prueba", "PROPIETARIO");
        var economico = anunciar(propietario, "Departamento tranquilo", "Campoy", "980");
        anunciar(propietario, "Dúplex con terraza", "Campoy", "1600");
        anunciar(propietario, "Piso en otra zona", "Zárate", "850");
        String lista = "/?vista=buscar&zona=Campoy&orden=precio-asc";
        String mapa = "/?vista=buscar&zona=Campoy&orden=precio-asc&modo=mapa";

        assertThat(pagina(get(lista))).containsSubsequence("Departamento tranquilo", "Dúplex con terraza")
                .doesNotContain("Piso en otra zona", "id=\"datosMapa\"")
                .contains("href=\"" + html(mapa) + "\"");
        String fichaMapa = mapa + "&inmueble=" + economico.getIdInmueble() + "&accion=ficha";
        assertThat(pagina(get(mapa))).contains("id=\"datosMapa\"", "href=\"" + html(fichaMapa) + "\"")
                .doesNotContain("Piso en otra zona");
        assertThat(pagina(get(fichaMapa))).contains("Volver al mapa", "href=\"" + html(mapa) + "\"",
                        "Departamento tranquilo", "Agendar visita")
                .doesNotContain("Dúplex con terraza", economico.getCodigoDocumento());
    }

    @Test
    void ordenarReutilizaLosFiltrosAplicadosConSusAcentosYElModoMapa() throws Exception {
        var propietario = cuenta("Propietario para ordenar", "PROPIETARIO");
        anunciar(propietario, "Inmueble en Zárate", "Zárate", "1100");

        String html = pagina(get("/").param("vista", "buscar").param("zona", "Zárate")
                .param("modo", "mapa").param("orden", "precio-asc"));

        assertThat(html).contains("name=\"zona\" value=\"Zárate\"", "name=\"modo\" value=\"mapa\"",
                "id=\"ordenCatalogo\" name=\"orden\" class=\"form-select\"", "name=\"orden\" value=\"precio-asc\"");
    }

    @Test
    void visitaRetomaLaFichaConLosFiltrosYLaVistaDeOrigen() throws Exception {
        var inmueble = anunciar(cuenta("Propietario", "PROPIETARIO"), "Piso en Bayóvar", "Bayóvar", "1000");
        var visitante = cuenta("Visitante", "INQUILINO");
        visitante.setTelefono("912345678");
        usuarios.saveAndFlush(visitante);
        String regreso = "/?vista=buscar&zona=Bay%C3%B3var&modo=mapa&orden=precio-desc&inmueble="
                + inmueble.getIdInmueble() + "&accion=visita";
        assertThat(pagina(get("/?vista=login").param("regreso", regreso)))
                .contains("value=\"" + html(regreso) + "\"");
        assertThat(pagina(get(URI.create(regreso)).with(como(visitante))))
                .contains("Volver al mapa", "value=\"912345678\"", "data-modal-inicial=\"modalVisita" + inmueble.getIdInmueble() + "\"");
    }

    @Test
    void enlaceDeUnAnuncioRetiradoVuelveALosResultados() throws Exception {
        var retirado = anunciar(cuenta("Propietario", "PROPIETARIO"), "Anuncio retirado", "Campoy", "1200");
        retirado.setSelloVerificacion("RECHAZADO");
        inmuebles.saveAndFlush(retirado);
        assertThat(pagina(get("/?vista=buscar&zona=Campoy&inmueble=" + retirado.getIdInmueble() + "&accion=ficha")))
                .contains("El anuncio ya no está disponible", "Alquileres en Campoy").doesNotContain("Anuncio retirado");
    }

    private Inmueble anunciar(Usuario propietario, String titulo, String zona, String precio) {
        var inmueble = propiedad(propietario);
        inmueble.setTitulo(titulo);
        inmueble.setZonaSjl(zona);
        inmueble.setPrecioMensualSoles(new BigDecimal(precio));
        return inmuebles.saveAndFlush(inmueble);
    }

    private String pagina(MockHttpServletRequestBuilder solicitud) throws Exception {
        return navegador.perform(solicitud).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }

    private String html(String enlace) {
        return enlace.replace("&", "&amp;");
    }
}
