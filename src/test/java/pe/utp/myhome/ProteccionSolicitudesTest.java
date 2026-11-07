package pe.utp.myhome;

import org.junit.jupiter.api.Test;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ProteccionSolicitudesTest extends PruebasBackendBase {
    @Test
    void formularioDesdeOtroOrigenEsRechazado() throws Exception {
        navegador.perform(post("/registro").header("Origin", "https://otro.example.invalid"))
                .andExpect(status().isForbidden());
    }

    @Test
    void origenConPrefijoParecidoNoEsAceptado() throws Exception {
        navegador.perform(post("/registro").header("Origin", "http://localhost.otro.example.invalid"))
                .andExpect(status().isForbidden());
    }

    @Test
    void solicitudSinOrigenNiTokenEsRechazada() throws Exception {
        navegador.perform(post("/registro")).andExpect(status().isForbidden());
    }

    @Test
    void metadatosDeOtroSitioNoBastanParaAutorizar() throws Exception {
        navegador.perform(post("/registro").header("Origin", "http://localhost").header("Sec-Fetch-Site", "cross-site"))
                .andExpect(status().isForbidden());
    }

    @Test
    void tokenValidoPermiteClienteSinCabecerasDeNavegador() throws Exception {
        simularDniEncontrado("87777777");
        navegador.perform(post("/registro").with(csrf()).param("nombreCompleto", "Cliente con token")
                .param("correo", "token@example.invalid").param("password", CLAVE)
                .param("dni", "87777777").param("rol", "INQUILINO"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void refererDelMismoOrigenPermiteFormularioExistente() throws Exception {
        simularDniEncontrado("88888888");
        navegador.perform(post("/registro").header("Referer", "http://localhost/?vista=registro")
                .param("nombreCompleto", "Cliente con referencia").param("correo", "referer@example.invalid")
                .param("password", CLAVE).param("dni", "88888888").param("rol", "INQUILINO"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void origenNuloNoEsUnOrigenConfiable() throws Exception {
        navegador.perform(post("/registro").header("Origin", "null").header("Referer", "http://localhost/"))
                .andExpect(status().isForbidden());
    }

    @Test
    void cancelarPorGetNoModificaRegistros() throws Exception {
        var usuario = cuenta("Usuario autenticado", "INQUILINO");
        navegador.perform(get("/visitas/cancelar?idCita=1").with(como(usuario)))
                .andExpect(status().isForbidden());
    }

    @Test
    void cierreDesdeSitioExternoEsRechazado() throws Exception {
        var usuario = cuenta("Usuario con sesión", "INQUILINO");
        navegador.perform(get("/logout").with(como(usuario)).header("Referer", "http://otro.example.invalid/"))
                .andExpect(status().isForbidden());
    }

    @Test
    void enlaceDeCierreInternoSigueFuncionando() throws Exception {
        var usuario = cuenta("Usuario con sesión", "INQUILINO");
        navegador.perform(get("/logout").with(como(usuario)).header("Referer", "http://localhost/?vista=inicio"))
                .andExpect(redirectedUrl("/?vista=inicio"));
    }

    @Test
    void tokenPuedeObtenerseDesdeElMismoSitio() throws Exception {
        navegador.perform(get("/sesion/csrf")).andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }
}
