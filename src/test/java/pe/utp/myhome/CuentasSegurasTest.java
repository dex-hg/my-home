package pe.utp.myhome;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
import pe.utp.myhome.seguridad.UsuarioAutenticado;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CuentasSegurasTest extends PruebasBackendBase {
    @Test
    void registroPublicoRechazaAdministrador() throws Exception {
        navegador.perform(post("/registro").header("Origin", "http://localhost")
                .param("nombreCompleto", "Cuenta ficticia").param("correo", "administrador@example.invalid")
                .param("password", CLAVE).param("dni", "81111111").param("rol", "ADMIN"))
                .andExpect(status().isBadRequest());
        assertThat(usuarios.count()).isZero();
    }

    @Test
    void registroNoAceptaIdentificadorNiEstadoInterno() throws Exception {
        var victima = cuenta("Cuenta preservada", "INQUILINO");
        navegador.perform(post("/registro").header("Origin", "http://localhost")
                .param("idUsuario", victima.getIdUsuario().toString()).param("estadoCuenta", "ACTIVO")
                .param("nombreCompleto", "Intento de reemplazo").param("correo", "otra@example.invalid")
                .param("password", CLAVE).param("dni", "82222222").param("rol", "PROPIETARIO"))
                .andExpect(status().isBadRequest());
        assertThat(usuarios.findById(victima.getIdUsuario()).orElseThrow().getNombreCompleto()).isEqualTo("Cuenta preservada");
        assertThat(usuarios.count()).isEqualTo(1);
    }

    @Test
    void registroSinContrasenaNoCreaCuenta() throws Exception {
        navegador.perform(post("/registro").header("Origin", "http://localhost")
                .param("nombreCompleto", "Cuenta sin clave").param("correo", "sinclave@example.invalid")
                .param("dni", "83333333").param("rol", "INQUILINO"))
                .andExpect(status().isBadRequest());
        assertThat(usuarios.count()).isZero();
    }

    @Test
    void registroConservaFormularioYGuardaSoloHash() throws Exception {
        navegador.perform(post("/registro").header("Origin", "http://localhost")
                .param("nombreCompleto", "Cuenta de registro").param("correo", " CUENTA@EXAMPLE.INVALID ")
                .param("password", CLAVE).param("dni", "84444444").param("rol", "INQUILINO"))
                .andExpect(status().is3xxRedirection());
        var cuenta = usuarios.buscarPorCorreo("cuenta@example.invalid").orElseThrow();
        assertThat(cuenta.getContrasenaHash()).isNotEqualTo(CLAVE);
        assertThat(codificador.matches(CLAVE, cuenta.getContrasenaHash())).isTrue();
        assertThat(cuenta.getIdRol()).isEqualTo(roles.buscarIdentificador("INQUILINO"));
    }

    @Test
    void loginRenuevaSesionYLimpiaCredenciales() throws Exception {
        var usuario = cuenta("Cuenta de sesión", "INQUILINO");
        MockHttpSession anterior = new MockHttpSession();
        anterior.setAttribute("idsCitasSesion", java.util.List.of(999L));
        String identificadorAnterior = anterior.getId();
        var resultado = navegador.perform(post("/login").session(anterior).header("Origin", "http://localhost")
                .with(solicitud -> {
                    solicitud.setRequestedSessionId(identificadorAnterior);
                    solicitud.setRequestedSessionIdValid(true);
                    return solicitud;
                })
                .param("correo", usuario.getCorreo()).param("password", CLAVE))
                .andExpect(redirectedUrl("/?vista=buscar")).andReturn();
        var nueva = resultado.getRequest().getSession(false);
        assertThat(nueva.getId()).isNotEqualTo(identificadorAnterior);
        assertThat(nueva.getAttribute("idsCitasSesion")).isNull();
        SecurityContext contexto = (SecurityContext) nueva.getAttribute("SPRING_SECURITY_CONTEXT");
        assertThat(((UsuarioAutenticado) contexto.getAuthentication().getPrincipal()).getPassword()).isNull();
    }

    @Test
    void cuentaInactivaNoIngresa() throws Exception {
        var usuario = cuenta("Cuenta inactiva", "INQUILINO");
        usuario.setEstadoCuenta("INACTIVO");
        usuarios.saveAndFlush(usuario);
        var resultado = navegador.perform(post("/login").header("Origin", "http://localhost")
                .param("correo", usuario.getCorreo()).param("password", CLAVE))
                .andExpect(redirectedUrlPattern("/?vista=login&err=*")).andReturn();
        assertThat(resultado.getRequest().getSession(false)).isNull();
    }

    @Test
    void rolesSeResuelvenPorNombreYNoPorNumeroFijo() throws Exception {
        int identificadorOriginal = roles.buscarIdentificador("PROPIETARIO");
        consultas.update("UPDATE roles SET id_rol = 123 WHERE nombre_rol='PROPIETARIO'");
        try {
            navegador.perform(post("/registro").header("Origin", "http://localhost")
                    .param("nombreCompleto", "Rol con otra clave").param("correo", "rol@example.invalid")
                    .param("password", CLAVE).param("dni", "85555555").param("rol", "PROPIETARIO"))
                    .andExpect(status().is3xxRedirection());
            assertThat(usuarios.buscarPorCorreo("rol@example.invalid").orElseThrow().getIdRol()).isEqualTo(123);
        } finally {
            usuarios.deleteAll();
            consultas.update("UPDATE roles SET id_rol = ? WHERE nombre_rol='PROPIETARIO'", identificadorOriginal);
        }
    }

    @Test
    void mismoCorreoNormalizadoNoSeRegistraDosVeces() throws Exception {
        var usuario = cuenta("Primera cuenta", "INQUILINO");
        navegador.perform(post("/registro").header("Origin", "http://localhost")
                .param("nombreCompleto", "Cuenta duplicada").param("correo", usuario.getCorreo().toUpperCase(java.util.Locale.ROOT))
                .param("password", UUID.randomUUID().toString()).param("dni", "86666666").param("rol", "INQUILINO"))
                .andExpect(status().isConflict());
        assertThat(usuarios.count()).isEqualTo(1);
    }
}
