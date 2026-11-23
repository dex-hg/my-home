package pe.utp.myhome;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import tools.jackson.databind.json.JsonMapper;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ProteccionSolicitudesTest extends PruebasBackendBase {
    @Test
    void unEnlaceNoPuedeMostrarAvisosDelSistema() throws Exception {
        navegador.perform(get("/").param("vista", "login")
                        .param("err", "Aviso externo").param("msg", "Confirmación externa"))
                .andExpect(status().isOk())
                .andExpect(model().attributeDoesNotExist("mensajeError", "mensajeExito"));
    }

    @Test
    void formularioDesdeOtroOrigenEsRechazado() throws Exception {
        navegador.perform(post("/registro").header("Origin", "https://otro.example.invalid"))
                .andExpect(status().isForbidden());
    }

    @Test
    void inclusoUnFormularioDelMismoOrigenRequiereToken() throws Exception {
        navegador.perform(post("/registro").header("Origin", "http://localhost")
                        .header("Referer", "http://localhost/?vista=registro"))
                .andExpect(status().isForbidden());
        navegador.perform(post("/login").header("Origin", "http://localhost").with(csrf().useInvalidToken()))
                .andExpect(status().isForbidden());
    }

    @Test
    void tokenValidoPermiteClienteSinCabecerasDeNavegador() throws Exception {
        simularDniEncontrado("87777777");
        navegador.perform(post("/registro").with(csrf())
                .param("correo", "token@example.invalid").param("password", CLAVE)
                .param("dni", "87777777").param("rol", "INQUILINO"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void lasCredencialesSoloSeAceptanDentroDelFormulario() throws Exception {
        navegador.perform(post("/login").with(csrf()).queryParam("correo", "privado@example.invalid")
                        .param("password", CLAVE))
                .andExpect(status().isBadRequest());
        navegador.perform(post("/login").with(csrf()).param("correo", "privado@example.invalid", "segundo@example.invalid")
                        .param("password", CLAVE))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cancelarPorGetNoModificaRegistros() throws Exception {
        var usuario = cuenta("Usuario autenticado", "INQUILINO");
        navegador.perform(get("/visitas/cancelar?idCita=1").with(como(usuario)))
                .andExpect(status().isForbidden());
    }

    @Test
    void elLoginRenuevaElTokenYElCierreRequierePostConTokenVigente() throws Exception {
        var usuario = cuenta("Usuario con sesión", "INQUILINO");
        var sesion = new MockHttpSession();
        String anterior = tokenDeSesion(sesion);
        navegador.perform(post("/login").session(sesion).header("X-CSRF-TOKEN", anterior)
                        .param("correo", usuario.getCorreo()).param("password", CLAVE))
                .andExpect(redirectedUrl("/?vista=panel"));
        navegador.perform(get("/logout").session(sesion).header("Referer", "http://localhost/"))
                .andExpect(status().isForbidden());
        navegador.perform(post("/logout").session(sesion).header("X-CSRF-TOKEN", anterior))
                .andExpect(status().isForbidden());
        navegador.perform(post("/logout").session(sesion).header("X-CSRF-TOKEN", tokenDeSesion(sesion)))
                .andExpect(redirectedUrl("/?vista=inicio"));
    }

    @Test
    void protegeLaPaginaYLosEnlacesDeActivacionConCabeceras() throws Exception {
        navegador.perform(get("/?vista=login")).andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", containsString("script-src 'self'")))
                .andExpect(header().string("Content-Security-Policy", containsString("style-src 'self';")))
                .andExpect(header().string("Content-Security-Policy",
                        containsString("img-src 'self' data: blob: https://tile.openstreetmap.org;")))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(content().string(containsString("content=\"noindex, nofollow\"")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        navegador.perform(get("/activar-acceso").param("token", "invitacion-ficticia"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    private String tokenDeSesion(MockHttpSession sesion) throws Exception {
        byte[] respuesta = navegador.perform(get("/sesion/csrf").session(sesion)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.token").isNotEmpty()).andReturn().getResponse().getContentAsByteArray();
        return JsonMapper.shared().readTree(respuesta).path("token").stringValue();
    }
}
