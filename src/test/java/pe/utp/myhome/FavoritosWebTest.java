package pe.utp.myhome;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class FavoritosWebTest extends PruebasBackendBase {
    private static final String LISTA = "/?vista=favoritos";

    @Test
    void vuelveALaBusquedaOFichaTrasElIngresoYGuardaPorCuentaEntreSesiones() throws Exception {
        var titular = cuenta("Titular del inmueble", "PROPIETARIO");
        var interesado = cuenta("Primer favorito", "INQUILINO");
        var otraCuenta = cuenta("Otra cuenta", "INQUILINO");
        var inmueble = propiedad(titular);
        String busqueda = "/?vista=buscar&zona=Campoy&modo=mapa";
        String ficha = busqueda + "&inmueble=" + inmueble.getIdInmueble() + "&accion=ficha";
        assertThat(pagina(get(busqueda))).contains("Inicia sesión para guardar", "regreso=");
        assertThat(pagina(get(ficha))).contains("Inicia sesión para guardar", "regreso=");
        assertThat(pagina(get("/?vista=panel").with(como(interesado)))).contains("Favoritos");
        for (String regreso : new String[]{busqueda, ficha}) {
            var ingreso = ingresar(interesado, regreso);
            var sesion = sesion(ingreso);
            navegador.perform(cambiar(inmueble, true).session(sesion).param("regreso", regreso)).andExpect(redirectedUrl(regreso));
            assertThat(pagina(get(regreso).session(sesion))).contains("Quitar de favoritos", "aria-pressed=\"true\"");
        }
        assertThat(consultas.queryForObject("SELECT count(*) FROM favoritos_inmueble", Integer.class)).isEqualTo(1);
        var siguiente = sesion(ingresar(interesado, "/?vista=panel"));
        assertThat(pagina(get(LISTA).session(siguiente))).contains(inmueble.getTitulo(), "Ver ficha", "Quitar de favoritos");
        assertThat(pagina(get(LISTA).with(como(otraCuenta)))).doesNotContain(inmueble.getTitulo());
        navegador.perform(cambiar(inmueble, false).with(como(otraCuenta))).andExpect(redirectedUrl(LISTA));
        assertThat(consultas.queryForObject("SELECT count(*) FROM favoritos_inmueble", Integer.class)).isEqualTo(1);
        navegador.perform(cambiar(inmueble, false).session(siguiente)).andExpect(redirectedUrl(LISTA));
        assertThat(pagina(get(LISTA).session(siguiente))).contains("Guarda los anuncios que te interesen").doesNotContain(inmueble.getTitulo());
    }

    @Test
    void unFavoritoOcultoConservaSoloElTituloOriginalYPermiteQuitarlo() throws Exception {
        var titular = cuenta("Titular del inmueble", "PROPIETARIO");
        var interesado = cuenta("Titular del favorito", "INQUILINO");
        var inmueble = propiedad(titular);
        navegador.perform(cambiar(inmueble, true).with(como(interesado))).andExpect(redirectedUrl(LISTA));
        navegador.perform(post("/inmuebles/vigencia").with(como(titular)).with(csrf()).param("operacion", "PAUSAR")
                .param("idInmueble", inmueble.getIdInmueble().toString()).param("versionInmueble", inmueble.getVersion().toString()))
                .andExpect(status().is3xxRedirection());
        var pausado = inmuebles.findById(inmueble.getIdInmueble()).orElseThrow();
        pausado.setTitulo("Título nuevo mientras está oculto");
        inmuebles.saveAndFlush(pausado);
        String lista = pagina(get(LISTA).with(como(interesado)));
        assertThat(lista).contains("Pausado", inmueble.getTitulo(), "Quitar de favoritos")
                .doesNotContain("Título nuevo mientras está oculto", "S/ 1,000.00", "Ver ficha");
        pausado = inmuebles.findById(inmueble.getIdInmueble()).orElseThrow();
        pausado.marcarAlquilado();
        inmuebles.saveAndFlush(pausado);
        assertThat(pagina(get(LISTA).with(como(interesado)))).contains("Alquilado", inmueble.getTitulo()).doesNotContain("Ver ficha");
        navegador.perform(cambiar(inmueble, false).with(como(interesado))).andExpect(redirectedUrl(LISTA));
        assertThat(consultas.queryForObject("SELECT count(*) FROM favoritos_inmueble", Integer.class)).isZero();
    }

    @Test
    void rechazaLaMutacionSinCsrfYNoPermiteGuardarUnAnuncioOculto() throws Exception {
        var inmueble = propiedad(cuenta("Propietario para prueba", "PROPIETARIO"));
        var interesado = cuenta("Solicitante de favorito", "INQUILINO");
        navegador.perform(get(LISTA)).andExpect(redirectedUrl("/?vista=login"));
        navegador.perform(post("/favoritos/cambiar").with(como(interesado)).header("Origin", "http://localhost")
                .param("idInmueble", inmueble.getIdInmueble().toString()).param("guardar", "true")).andExpect(status().isForbidden());
        navegador.perform(cambiar(inmueble, true).param("regreso", "//exterior.invalid/ruta"))
                .andExpect(redirectedUrl("/?vista=login"));
        inmueble.setSelloVerificacion("PENDIENTE DE VALIDACIÓN");
        inmuebles.saveAndFlush(inmueble);
        navegador.perform(cambiar(inmueble, true).with(como(interesado))).andExpect(status().isNotFound());
        assertThat(consultas.queryForObject("SELECT count(*) FROM favoritos_inmueble", Integer.class)).isZero();
    }

    private MockHttpServletRequestBuilder cambiar(Inmueble inmueble, boolean guardar) {
        return post("/favoritos/cambiar").with(csrf()).param("idInmueble", inmueble.getIdInmueble().toString())
                .param("guardar", Boolean.toString(guardar));
    }

    private MvcResult ingresar(Usuario interesado, String regreso) throws Exception {
        var envio = navegador.perform(post("/login").with(solicitud -> { solicitud.setRemoteAddr("192.0.2.57"); return solicitud; })
                .with(csrf()).param("correo", interesado.getCorreo())
                .param("password", CLAVE).param("regreso", regreso));
        return envio.andExpect(redirectedUrl(regreso)).andReturn();
    }

    private MockHttpSession sesion(MvcResult resultado) { return (MockHttpSession) resultado.getRequest().getSession(false); }

    private String pagina(MockHttpServletRequestBuilder solicitud) throws Exception {
        return navegador.perform(solicitud).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
