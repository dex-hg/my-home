package pe.utp.myhome;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.correo.CapturaCorreoPruebas;
import pe.utp.myhome.correo.CapturaCorreoPruebas.BuzonPruebas;
import pe.utp.myhome.cuenta.*;
import pe.utp.myhome.seguridad.ServicioSesion;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Import(CapturaCorreoPruebas.class)
@TestPropertySource(properties = {"myhome.correo.clave-codigos=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
        "myhome.correo.intervalo-avisos=PT1H"})
class EntregaAdministrativaTest extends PruebasBackendBase {
    private static final String CODIGO = "/registro/codigo";
    private static final AtomicInteger DIRECCIONES = new AtomicInteger();
    private final String numeroPrueba = Integer.toHexString(DIRECCIONES.incrementAndGet());
    private final String direccionPrueba = "2001:db8:1::" + numeroPrueba;
    private final String correoCliente = "cliente-" + numeroPrueba + "@example.invalid";
    @Autowired ServicioInvitaciones servicio;
    @Autowired RepositorioInvitaciones invitaciones;
    @Autowired ServicioPerfil perfiles;
    @Autowired ServicioSesion sesiones;
    @Autowired BuzonPruebas buzon;
    @Autowired CapturaCorreoPruebas.RelojPruebas reloj;

    @BeforeEach
    void reiniciarCorreo() { buzon.limpiar(); reloj.reiniciar(); }

    @Test
    void soloElPrincipalPuedeEmitirInvitaciones() throws Exception {
        navegador.perform(post("/admin/invitaciones").with(csrf())
                        .param("correo", "cliente@example.invalid")).andExpect(status().is3xxRedirection());
        var propietario = cuenta("Propietario", "PROPIETARIO");
        navegador.perform(post("/admin/invitaciones").with(como(propietario)).with(csrf())
                        .param("correo", "cliente@example.invalid")).andExpect(status().isForbidden());
        var operativo = cuenta("Operativo", "ADMIN");
        navegador.perform(post("/admin/invitaciones").with(como(operativo)).with(csrf())
                .param("correo", "cliente@example.invalid").param("contrasenaActual", CLAVE)).andExpect(status().isForbidden());
        var administrador = designarPrincipal(cuenta("Administrador", "ADMIN"));
        navegador.perform(post("/admin/invitaciones").with(como(administrador)).with(csrf())
                        .param("correo", "cliente@example.invalid").param("rol", "ADMIN")).andExpect(status().isBadRequest());
        assertThat(invitaciones.count()).isZero();
    }

    @Test
    void emitirYRevocarExigenLaContrasenaActualParaCadaAccion() throws Exception {
        var administrador = designarPrincipal(cuenta("Administrador", "ADMIN"));
        String correo = "cliente@example.invalid";
        navegador.perform(post("/admin/invitaciones").with(como(administrador)).with(csrf())
                        .param("correo", correo))
                .andExpect(flash().attributeExists("mensajeError"));
        assertThat(invitaciones.count()).isZero();
        var creacion = navegador.perform(post("/admin/invitaciones").with(como(administrador)).with(csrf())
                        .param("correo", correo).param("contrasenaActual", CLAVE))
                .andExpect(flash().attributeExists("invitacionCreada")).andReturn();
        String pagina = navegador.perform(get("/?vista=admin&seccion=accesos").with(como(administrador))
                        .flashAttrs(creacion.getFlashMap())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(pagina).contains("/activar-acceso#token=").doesNotContain("/activar-acceso?token=");
        var invitacion = invitaciones.findAll().getFirst();
        String id = invitacion.getIdInvitacion().toString();
        navegador.perform(post("/admin/invitaciones/revocar").with(como(administrador)).with(csrf())
                        .param("idInvitacion", id).param("contrasenaActual", "Clave incorrecta"))
                .andExpect(flash().attribute("mensajeError", "La contraseña actual no es correcta."));
        assertThat(invitaciones.findById(invitacion.getIdInvitacion()).orElseThrow().getRevocadaEn()).isNull();
        navegador.perform(post("/admin/invitaciones/revocar").with(como(administrador))
                        .param("idInvitacion", id).param("contrasenaActual", CLAVE))
                .andExpect(status().isForbidden());
        navegador.perform(post("/admin/invitaciones/revocar").with(como(administrador)).with(csrf())
                        .param("idInvitacion", id).param("contrasenaActual", CLAVE))
                .andExpect(flash().attribute("mensajeExito", "Invitación revocada."));
        assertThat(invitaciones.findById(invitacion.getIdInvitacion()).orElseThrow().getRevocadaEn()).isNotNull();
    }

    @Test
    void elClienteActivaSuCuentaYEntraConSuPropiaClave() throws Exception {
        var invitacion = invitar(correoCliente);
        var almacenada = invitaciones.findAll().getFirst();
        assertThat(almacenada.getHashToken()).hasSize(64).isNotEqualTo(invitacion.token());
        assertThat(almacenada.getVenceEn()).isAfter(OffsetDateTime.now().plusHours(47));
        navegador.perform(get("/activar-acceso").param("token", invitacion.token()))
                .andExpect(redirectedUrl("/activar-acceso"))
                .andExpect(flash().attribute("tokenActivacionPendiente", invitacion.token()));
        navegador.perform(post("/activar-acceso/enlace").param("token", invitacion.token()))
                .andExpect(status().isForbidden());
        var validacion = navegador.perform(post("/activar-acceso/enlace").with(csrf()).param("token", invitacion.token()))
                .andExpect(redirectedUrl("/activar-acceso")).andReturn();
        String pagina = navegador.perform(get("/activar-acceso").flashAttrs(validacion.getFlashMap()))
                .andExpect(status().isOk()).andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(pagina).contains(correoCliente, "Configura tu acceso").doesNotContain("name=\"nombreCompleto\"");
        simularDniEncontrado("71999111");
        var pendiente = iniciarActivacion(invitacion);
        assertThat(usuarios.buscarPorCorreo(correoCliente)).isEmpty();
        assertThat(invitaciones.findAll().getFirst().getUsadaEn()).isNull();
        assertThat(buzon.ultimo().destinatario()).isEqualTo(correoCliente);
        navegador.perform(confirmar(pendiente)).andExpect(redirectedUrl("/?vista=login"));
        var cliente = usuarios.buscarPorCorreo(correoCliente).orElseThrow();
        assertThat(cliente.getRol()).isEqualTo("ADMIN");
        assertThat(cliente.isCorreoVerificado()).isTrue();
        assertThat(cliente.isAdministradorPrincipal()).isFalse();
        assertThat(cliente.getNombreCompleto()).isEqualTo("Nombre de prueba Ficticio");
        assertThat(codificador.matches(CLAVE, cliente.getContrasenaHash())).isTrue();
        navegador.perform(post("/login").with(csrf()).param("correo", cliente.getCorreo())
                        .param("password", CLAVE)).andExpect(redirectedUrl("/?vista=admin"));
        assertThatThrownBy(() -> servicio.consultar(invitacion.token())).isInstanceOf(ExcepcionOperacion.class);
        assertThat(usuarios.count()).isEqualTo(2);
    }

    @Test
    void renovarRevocarOVencerUnEnlaceImpideSuUso() {
        var primera = invitar("cliente@example.invalid");
        var segunda = servicio.crear("cliente@example.invalid", CLAVE, null).creada();
        assertThatThrownBy(() -> servicio.consultar(primera.token())).isInstanceOf(ExcepcionOperacion.class);
        var pendiente = invitaciones.findAll().stream().filter(fila -> fila.getRevocadaEn() == null).findFirst().orElseThrow();
        servicio.revocar(pendiente.getIdInvitacion(), CLAVE, null);
        assertThatThrownBy(() -> servicio.consultar(segunda.token())).isInstanceOf(ExcepcionOperacion.class);
        var tercera = servicio.crear("cliente@example.invalid", CLAVE, null).creada();
        var caducada = invitaciones.findAll().stream().filter(fila -> fila.getRevocadaEn() == null).findFirst().orElseThrow();
        caducada.setCreadaEn(OffsetDateTime.now().minusDays(3));
        caducada.setVenceEn(OffsetDateTime.now().minusDays(1));
        invitaciones.saveAndFlush(caducada);
        assertThatThrownBy(() -> servicio.consultar(tercera.token())).isInstanceOf(ExcepcionOperacion.class);
    }

    @Test
    void unErrorDeActivacionNoConsumeElEnlaceNiGuardaLaContrasena() throws Exception {
        var invitacion = invitar("cliente@example.invalid");
        var respuesta = navegador.perform(datosActivacion(invitacion, "71999111", "Diferente"))
                .andExpect(status().is3xxRedirection()).andReturn();
        assertThat(respuesta.getFlashMap().toString()).doesNotContain(CLAVE, "Diferente");
        assertThat(invitaciones.findAll().getFirst().getUsadaEn()).isNull();
        assertThat(usuarios.count()).isEqualTo(1);
        assertThat(servicio.consultar(invitacion.token()).getCorreo()).isEqualTo("cliente@example.invalid");
    }

    @Test
    void activacionNoConsultaCuandoElNombreFueEnviadoOElDniNoEsUtilizable() throws Exception {
        var invitacion = invitar("cliente@example.invalid");
        var otraCuenta = cuenta("Nombre anterior", "INQUILINO");
        navegador.perform(datosActivacion(invitacion, "71999111", CLAVE).param("nombreCompleto", "Nombre manual"))
                .andExpect(status().isBadRequest());
        navegador.perform(datosActivacion(invitacion, "1234567", CLAVE))
                .andExpect(flash().attribute("mensajeError", "El DNI debe contener ocho dígitos."));
        navegador.perform(datosActivacion(invitacion, otraCuenta.getDni(), CLAVE))
                .andExpect(flash().attributeExists("mensajeError"));
        assertThat(invitaciones.findAll().getFirst().getUsadaEn()).isNull();
        assertThat(usuarios.count()).isEqualTo(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"dni\":\"71999111\"}",
            "{\"dni\":\"71999112\",\"nombres\":\"Ana\",\"apellidoPaterno\":\"Prueba\"}",
            """
            {"dni":"71999111","nombres":"Municipalidad","apellidoPaterno":"Distrital de","apellidoMaterno":"Costa"}
            """})
    void activacionRechazaUnaRespuestaDeDniInutilizable(String datos) throws Exception {
        var invitacion = invitar(correoCliente);
        simularDatosDni("71999111", datos);
        navegador.perform(confirmar(iniciarActivacion(invitacion)))
                .andExpect(redirectedUrl(CODIGO))
                .andExpect(flash().attributeExists("mensajeError"));
        assertThat(invitaciones.findAll().getFirst().getUsadaEn()).isNull();
        assertThat(usuarios.count()).isEqualTo(1);
    }

    @Test
    void activacionReintentaLaMismaInvitacionDespuesDeUnaCaida() throws Exception {
        var invitacion = invitar(correoCliente);
        simularConsultaDni("71999111", withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        simularDniEncontrado("71999111");
        var pendiente = iniciarActivacion(invitacion);
        var respuesta = navegador.perform(confirmar(pendiente))
                .andExpect(redirectedUrl(CODIGO))
                .andExpect(flash().attributeExists("mensajeError"))
                .andReturn();
        assertThat(respuesta.getFlashMap().toString()).doesNotContain(CLAVE);
        assertThat(invitaciones.findAll().getFirst().getUsadaEn()).isNull();
        navegador.perform(get(CODIGO).session(pendiente.sesion()).flashAttrs(respuesta.getFlashMap()))
                .andExpect(model().attribute("destinoRegistro", correoCliente));
        navegador.perform(confirmar(pendiente)).andExpect(redirectedUrl("/?vista=login"));
    }

    @Test
    void dosActivacionesSimultaneasSoloCreanUnaCuenta() throws Exception {
        var invitacion = invitar(correoCliente);
        simularDniEncontrado("71999111");
        var pendiente = iniciarActivacion(invitacion);
        var salida = new CountDownLatch(1);
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            Callable<String> activar = () -> {
                salida.await(5, TimeUnit.SECONDS);
                return navegador.perform(confirmar(pendiente)).andReturn().getResponse().getRedirectedUrl();
            };
            var primera = ejecutor.submit(activar);
            var segunda = ejecutor.submit(activar);
            salida.countDown();
            assertThat(java.util.List.of(primera.get(10, TimeUnit.SECONDS), segunda.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("/?vista=login", "/?vista=registro");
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
        navegador.perform(post("/login").with(csrf()).param("correo", administrador.getCorreo())
                        .param("password", CLAVE)).andExpect(redirectedUrl("/?vista=login"));
        navegador.perform(post("/login").with(csrf()).param("correo", administrador.getCorreo())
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
        actuarComo(designarPrincipal(cuenta("Administrador", "ADMIN")));
        return servicio.crear(correo, CLAVE, null).creada();
    }

    private record ActivacionPendiente(MockHttpSession sesion, String codigo) { }

    private ActivacionPendiente iniciarActivacion(ServicioInvitaciones.InvitacionCreada invitacion) throws Exception {
        var inicio = navegador.perform(datosActivacion(invitacion, "71999111", CLAVE)).andExpect(redirectedUrl(CODIGO)).andReturn();
        return new ActivacionPendiente((MockHttpSession) inicio.getRequest().getSession(false), buzon.ultimo().codigo());
    }

    private MockHttpServletRequestBuilder confirmar(ActivacionPendiente pendiente) {
        return post(CODIGO).session(pendiente.sesion()).with(csrf()).accept(MediaType.TEXT_HTML)
                .param("codigo", pendiente.codigo()).with(solicitud -> {
                    solicitud.setRemoteAddr(direccionPrueba);
                    return solicitud;
                });
    }

    private MockHttpServletRequestBuilder datosActivacion(ServicioInvitaciones.InvitacionCreada invitacion, String dni,
                                                            String confirmacion) {
        return post("/activar-acceso").with(csrf()).accept(MediaType.TEXT_HTML)
                .param("token", invitacion.token()).param("dni", dni).param("contrasena", CLAVE).param("confirmacion", confirmacion)
                .with(solicitud -> {
                    solicitud.setRemoteAddr(direccionPrueba);
                    return solicitud;
                });
    }
}
