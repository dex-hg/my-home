package pe.utp.myhome;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PerfilCuentaTest extends PruebasBackendBase {
    @Test
    void actualizaSoloElTelefonoDeLaCuentaAutenticadaYSigueEnSuSesion() throws Exception {
        var usuario = cuenta("Usuario de contacto", "INQUILINO");
        var otraCuenta = cuenta("Otra cuenta", "PROPIETARIO");
        navegador.perform(post("/cuenta/contacto").with(como(usuario)).header("Origin", "http://localhost")
                        .param("telefono", " 912345678 "))
                .andExpect(redirectedUrl("/?vista=cuenta#contacto"));
        assertThat(usuarios.findById(usuario.getIdUsuario()).orElseThrow().getTelefono()).isEqualTo("912345678");
        assertThat(usuarios.findById(otraCuenta.getIdUsuario()).orElseThrow().getTelefono()).isEmpty();
        String pagina = navegador.perform(get("/?vista=cuenta").with(como(usuario))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(pagina).contains("value=\"912345678\"");
    }

    @Test
    void unNumeroInvalidoNoReemplazaElTelefonoGuardado() throws Exception {
        var usuario = cuenta("Usuario", "PROPIETARIO");
        usuario.setTelefono("912345678");
        usuarios.saveAndFlush(usuario);
        for (String numero : new String[]{"123", "9123456789", "912abc678", "+51912345678"}) {
            var respuesta = navegador.perform(post("/cuenta/contacto").with(como(usuario))
                            .header("Origin", "http://localhost").param("telefono", numero))
                    .andExpect(redirectedUrl("/?vista=cuenta#contacto")).andReturn();
            assertThat(respuesta.getFlashMap().keySet()).contains("errorTelefono", "telefonoPrevio");
            assertThat(usuarios.findById(usuario.getIdUsuario()).orElseThrow().getTelefono()).isEqualTo("912345678");
        }
    }

    @Test
    void puedeRetirarUnTelefonoOpcional() throws Exception {
        var usuario = cuenta("Usuario", "ADMIN");
        usuario.setTelefono("912345678");
        usuarios.saveAndFlush(usuario);
        navegador.perform(post("/cuenta/contacto").with(como(usuario)).header("Origin", "http://localhost")
                        .param("telefono", " ")).andExpect(redirectedUrl("/?vista=cuenta#contacto"));
        assertThat(usuarios.findById(usuario.getIdUsuario()).orElseThrow().getTelefono()).isEmpty();
    }

    @Test
    void exigeSesionOrigenValidoYUnFormularioSinCamposAjenos() throws Exception {
        var usuario = cuenta("Usuario", "INQUILINO");
        navegador.perform(post("/cuenta/contacto").header("Origin", "http://localhost").param("telefono", "912345678"))
                .andExpect(redirectedUrl("/?vista=login"));
        navegador.perform(post("/cuenta/contacto").with(como(usuario)).param("telefono", "912345678"))
                .andExpect(status().isForbidden());
        navegador.perform(post("/cuenta/contacto").with(como(usuario)).header("Origin", "http://localhost")
                        .param("telefono", "912345678").param("idUsuario", usuario.getIdUsuario().toString()))
                .andExpect(status().isBadRequest());
        assertThat(usuarios.findById(usuario.getIdUsuario()).orElseThrow().getTelefono()).isEmpty();
    }
}
