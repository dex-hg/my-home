package pe.utp.myhome;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.*;
import pe.utp.myhome.seguridad.ServicioSesion;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class EntregaAdministrativaTest extends PruebasBackendBase {
    @Autowired ServicioInvitaciones servicio;
    @Autowired RepositorioInvitaciones invitaciones;
    @Autowired ServicioPerfil perfiles;
    @Autowired ServicioSesion sesiones;

    @Test
    void soloUnAdministradorPuedeEmitirInvitaciones() throws Exception {
        navegador.perform(post("/admin/invitaciones").header("Origin", "http://localhost")
                        .param("correo", "cliente@example.invalid")).andExpect(status().is3xxRedirection());
        var propietario = cuenta("Propietario", "PROPIETARIO");
        navegador.perform(post("/admin/invitaciones").with(como(propietario)).header("Origin", "http://localhost")
                        .param("correo", "cliente@example.invalid")).andExpect(status().isForbidden());
        var administrador = cuenta("Administrador", "ADMIN");
        navegador.perform(post("/admin/invitaciones").with(como(administrador)).header("Origin", "http://localhost")
                        .param("correo", "cliente@example.invalid").param("rol", "ADMIN")).andExpect(status().isBadRequest());
        assertThat(invitaciones.count()).isZero();
    }

    @Test
    void elClienteActivaSuCuentaYEntraConSuPropiaClave() throws Exception {
        var invitacion = invitar("cliente@example.invalid");
        var almacenada = invitaciones.findAll().getFirst();
        assertThat(almacenada.getHashToken()).hasSize(64).isNotEqualTo(invitacion.token());
        assertThat(almacenada.getVenceEn()).isAfter(OffsetDateTime.now().plusHours(47));
        String pagina = navegador.perform(get("/activar-acceso").param("token", invitacion.token()))
                .andExpect(status().isOk()).andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(pagina).contains("cliente@example.invalid", "Configura tu acceso");
        navegador.perform(post("/activar-acceso").header("Origin", "http://localhost").accept(MediaType.TEXT_HTML)
                        .param("token", invitacion.token()).param("nombreCompleto", "Cliente de pruebas")
                        .param("dni", "71999111").param("contrasena", CLAVE).param("confirmacion", CLAVE))
                .andExpect(redirectedUrl("/?vista=login"));
        var cliente = usuarios.buscarPorCorreo("cliente@example.invalid").orElseThrow();
        assertThat(cliente.getRol()).isEqualTo("ADMIN");
        assertThat(codificador.matches(CLAVE, cliente.getContrasenaHash())).isTrue();
        navegador.perform(post("/login").header("Origin", "http://localhost").param("correo", cliente.getCorreo())
                        .param("password", CLAVE)).andExpect(redirectedUrl("/?vista=admin"));
        assertThatThrownBy(() -> servicio.activar(invitacion.token(), "Otra persona", "71999112", CLAVE, CLAVE))
                .isInstanceOf(ExcepcionOperacion.class);
        assertThat(usuarios.count()).isEqualTo(2);
    }

    @Test
    void renovarRevocarOVencerUnEnlaceImpideSuUso() {
        var primera = invitar("cliente@example.invalid");
        var segunda = servicio.crear("cliente@example.invalid");
        assertThatThrownBy(() -> servicio.consultar(primera.token())).isInstanceOf(ExcepcionOperacion.class);
        var pendiente = invitaciones.findAll().stream().filter(fila -> fila.getRevocadaEn() == null).findFirst().orElseThrow();
        servicio.revocar(pendiente.getIdInvitacion());
        assertThatThrownBy(() -> servicio.consultar(segunda.token())).isInstanceOf(ExcepcionOperacion.class);
        var tercera = servicio.crear("cliente@example.invalid");
        var caducada = invitaciones.findAll().stream().filter(fila -> fila.getRevocadaEn() == null).findFirst().orElseThrow();
        caducada.setCreadaEn(OffsetDateTime.now().minusDays(3));
        caducada.setVenceEn(OffsetDateTime.now().minusDays(1));
        invitaciones.saveAndFlush(caducada);
        assertThatThrownBy(() -> servicio.consultar(tercera.token())).isInstanceOf(ExcepcionOperacion.class);
    }

    @Test
    void unErrorDeActivacionNoConsumeElEnlaceNiGuardaLaContrasena() throws Exception {
        var invitacion = invitar("cliente@example.invalid");
        var respuesta = navegador.perform(post("/activar-acceso").header("Origin", "http://localhost")
                        .param("token", invitacion.token()).param("nombreCompleto", "Cliente")
                        .param("dni", "71999111").param("contrasena", CLAVE).param("confirmacion", "Diferente"))
                .andExpect(status().is3xxRedirection()).andReturn();
        assertThat(respuesta.getFlashMap().toString()).doesNotContain(CLAVE, "Diferente");
        assertThat(invitaciones.findAll().getFirst().getUsadaEn()).isNull();
        assertThat(usuarios.count()).isEqualTo(1);
        assertThat(servicio.consultar(invitacion.token()).getCorreo()).isEqualTo("cliente@example.invalid");
    }

    @Test
    void dosActivacionesSimultaneasSoloCreanUnaCuenta() throws Exception {
        var invitacion = invitar("cliente@example.invalid");
        var salida = new CountDownLatch(1);
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            Callable<Boolean> activar = () -> {
                salida.await(5, TimeUnit.SECONDS);
                try {
                    servicio.activar(invitacion.token(), "Cliente de pruebas", "71999111", CLAVE, CLAVE);
                    return true;
                } catch (ExcepcionOperacion excepcion) {
                    return false;
                }
            };
            var primera = ejecutor.submit(activar);
            var segunda = ejecutor.submit(activar);
            salida.countDown();
            assertThat(java.util.List.of(primera.get(10, TimeUnit.SECONDS), segunda.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
        assertThat(usuarios.count()).isEqualTo(2);
    }

    @Test
    void cambiarLaClaveInvalidaLasSesionesAnteriores() throws Exception {
        var administrador = cuenta("Administrador", "ADMIN");
        actuarComo(administrador);
        String nueva = "Nueva-" + CLAVE;
        perfiles.cambiarContrasena(CLAVE, nueva, nueva);
        assertThat(sesiones.actual()).isNull();
        navegador.perform(get("/?vista=admin").with(como(administrador))).andExpect(redirectedUrl("/?vista=login"));
        navegador.perform(post("/login").header("Origin", "http://localhost").param("correo", administrador.getCorreo())
                        .param("password", CLAVE)).andExpect(redirectedUrlPattern("/?vista=login&err=*"));
        navegador.perform(post("/login").header("Origin", "http://localhost").param("correo", administrador.getCorreo())
                        .param("password", nueva)).andExpect(redirectedUrl("/?vista=admin"));
    }

    @Test
    void noPermiteCambiarLaClaveSinVerificarLaActual() {
        var administrador = cuenta("Administrador", "ADMIN");
        actuarComo(administrador);
        assertThatThrownBy(() -> perfiles.cambiarContrasena("Incorrecta-2026", "Nueva-2026", "Nueva-2026"))
                .isInstanceOf(ExcepcionOperacion.class);
        assertThat(codificador.matches(CLAVE, usuarios.findById(administrador.getIdUsuario()).orElseThrow().getContrasenaHash())).isTrue();
    }

    @Test
    void elEnlaceNoSirveSiSuEmisorYaNoEsAdministradorActivo() {
        var invitacion = invitar("cliente@example.invalid");
        var emisor = usuarios.findAll().getFirst();
        emisor.setEstadoCuenta("REQUIERE_RESTABLECIMIENTO");
        usuarios.saveAndFlush(emisor);
        assertThatThrownBy(() -> servicio.consultar(invitacion.token())).isInstanceOf(ExcepcionOperacion.class);
    }

    @Test
    void laActivacionYLosCambiosRequierenProteccionCsrf() throws Exception {
        var invitacion = invitar("cliente@example.invalid");
        navegador.perform(post("/activar-acceso").param("token", invitacion.token())).andExpect(status().isForbidden());
        var administrador = usuarios.findAll().getFirst();
        navegador.perform(post("/cuenta/contrasena").with(como(administrador))
                        .param("actual", CLAVE).param("nueva", "Cambio-2026").param("confirmacion", "Cambio-2026"))
                .andExpect(status().isForbidden());
        assertThat(invitaciones.findAll().getFirst().getUsadaEn()).isNull();
    }

    private ServicioInvitaciones.InvitacionCreada invitar(String correo) {
        actuarComo(cuenta("Administrador", "ADMIN"));
        return servicio.crear(correo);
    }
}
