package pe.utp.myhome;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MesaAdministrativaTest extends PruebasBackendBase {
    @Test
    void losContratosEstanSeparadosDeLaColaDeAnuncios() throws Exception {
        var administrador = designarPrincipal(cuenta("Administrador", "ADMIN"));
        propiedad(cuenta("Propietario", "PROPIETARIO"));
        String anuncios = navegador.perform(get("/?vista=admin").with(como(administrador))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(anuncios).contains("Anuncios por revisar").doesNotContain("id=\"acreditarInmueble\"", "id=\"correoInvitacion\"");
        String contratos = navegador.perform(get("/?vista=admin&seccion=contratos").with(como(administrador))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(contratos).contains("id=\"modalAcreditacion\"", "id=\"acreditarInmueble\"").doesNotContain("Anuncios por revisar");
        String accesos = navegador.perform(get("/?vista=admin&seccion=accesos").with(como(administrador))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(accesos).contains(administrador.getCorreo(), "Invitar administrador").doesNotContain(administrador.getContrasenaHash());
    }

    @Test
    void unOperativoConservaLaMesaConPermisosAcotados() throws Exception {
        var operativo = cuenta("Administrador operativo", "ADMIN");
        String pagina = navegador.perform(get("/?vista=admin").with(como(operativo))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(pagina).contains("Contratos y reseñas", "Nivel operativo").doesNotContain("Cuentas y vetos", "Administradores");
        navegador.perform(get("/?vista=admin&seccion=accesos").with(como(operativo))).andExpect(status().isForbidden());
        navegador.perform(get("/?vista=admin&seccion=cuentas").with(como(operativo))).andExpect(status().isForbidden());
    }
}
