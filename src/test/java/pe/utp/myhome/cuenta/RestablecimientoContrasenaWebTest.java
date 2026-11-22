package pe.utp.myhome.cuenta;

import java.time.Duration;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import pe.utp.myhome.PruebasBackendBase;
import pe.utp.myhome.correo.CapturaCorreoPruebas;
import pe.utp.myhome.correo.CapturaCorreoPruebas.BuzonPruebas;
import pe.utp.myhome.correo.CapturaCorreoPruebas.RelojPruebas;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named = "MYHOME_PRUEBAS_URL", matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/myhome_pruebas")
@Import(CapturaCorreoPruebas.class)
@TestPropertySource(properties = {"myhome.correo.intervalo-recuperacion=PT1H", "myhome.correo.intervalo-avisos=PT1H",
        "myhome.correo.clave-codigos=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="})
class RestablecimientoContrasenaWebTest extends PruebasBackendBase {
    private static final String SOLICITUD = "/recuperar-contrasena";
    private static final String ENLACE = SOLICITUD + "/enlace";
    private static final String NUEVA = SOLICITUD + "/nueva";
    private static final String INVALIDO = SOLICITUD + "/enlace-invalido";
    private static final String ENVIADA = SOLICITUD + "/solicitud-enviada";
    private static final String LOGIN = "/?vista=login";
    private static final String CLAVE_NUEVA = UUID.randomUUID().toString();
    private static final Pattern TOKEN = Pattern.compile("#token=([A-Za-z0-9_-]{43})");
    private static final AtomicInteger IPS = new AtomicInteger(0);
    @Autowired private ProcesadorRestablecimiento procesador;
    @Autowired private ServicioRestablecimiento restablecimiento;
    @Autowired private BuzonPruebas buzon;
    @Autowired private RelojPruebas reloj;
    private RequestPostProcessor ip;

    @BeforeEach
    void preparar() {
        buzon.limpiar();
        reloj.reiniciar();
        ip = nuevaIp();
    }

    @Test
    void laRespuestaEsIgualAunqueLaCuentaNoExistaNoEsteVerificadaOEsteVetada() throws Exception {
        var elegible = verificada();
        var sinVerificar = cuenta("Buzón sin verificar", "INQUILINO");
        var vetada = verificada();
        var inactiva = verificada();
        consultas.update("UPDATE usuarios SET vetado_hasta = CURRENT_TIMESTAMP + INTERVAL '1 hour' WHERE id_usuario = ?", vetada.getIdUsuario());
        consultas.update("UPDATE usuarios SET estado_cuenta = 'REQUIERE_RESTABLECIMIENTO' WHERE id_usuario = ?", inactiva.getIdUsuario());
        for (String correo : new String[]{"  " + elegible.getCorreo().toUpperCase(Locale.ROOT) + "  ", sinVerificar.getCorreo(),
                vetada.getCorreo(), inactiva.getCorreo(), "desconocido@example.invalid"}) {
            solicitar(correo, ip);
        }
        navegador.perform(get(ENVIADA)).andExpect(status().isOk()).andExpect(content().string(containsString(
                "Si el correo corresponde a una cuenta que puede recuperar el acceso, recibirás un enlace para restablecer tu contraseña.")));
        assertThat(buzon.recibidos()).isEmpty();
        procesador.procesar();
        assertThat(buzon.recibidos()).extracting(CapturaCorreoPruebas.Mensaje::destinatario).containsExactly(elegible.getCorreo());
        assertThat(buzon.ultimo().html()).contains("Restablecer contraseña", "hora de Lima");
        assertThat(TOKEN.matcher(buzon.ultimo().html()).find()).isTrue();
        assertThat(consultas.queryForObject("SELECT huella FROM restablecimientos_contrasena", String.class))
                .isEqualTo(TokensAcceso.huella(token()));
    }

    @Test
    void confirmaUnaVezYCierraSesionesSinSaltarElSegundoPaso() throws Exception {
        var cuenta = verificada();
        consultas.update("UPDATE usuarios SET dos_pasos = TRUE WHERE id_usuario = ?", cuenta.getIdUsuario());
        var anterior = iniciar(cuenta, CLAVE);
        var autenticada = sesion(navegador.perform(post("/login/codigo").session(anterior)
                .header("Origin", "http://localhost").param("codigo", buzon.ultimo().codigo()))
                .andExpect(redirectedUrl("/?vista=panel")).andReturn());
        navegador.perform(get("/?vista=cuenta").session(autenticada)).andExpect(status().isOk());

        String token = emitir(cuenta);
        navegador.perform(get(ENLACE)).andExpect(status().isOk()).andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("Cache-Control", "no-store"));
        var escaner = abrir(token);
        var titular = abrir(token);
        navegador.perform(get(NUEVA).session(escaner)).andExpect(content().string(containsString("Elige una nueva contraseña")));
        navegador.perform(get("/?vista=cuenta").session(titular)).andExpect(redirectedUrl(LOGIN));
        navegador.perform(confirmar(titular).param("confirmacion", CLAVE_NUEVA + "x"))
                .andExpect(redirectedUrl(NUEVA)).andExpect(flash().attribute("mensajeError", "Las contraseñas nuevas no coinciden."));
        navegador.perform(confirmar(titular).param("confirmacion", CLAVE_NUEVA)).andExpect(redirectedUrl(LOGIN))
                .andExpect(header().string("Cache-Control", "no-store"));
        navegador.perform(confirmar(escaner).param("confirmacion", CLAVE_NUEVA)).andExpect(redirectedUrl(INVALIDO));
        navegador.perform(get("/?vista=cuenta").session(autenticada)).andExpect(redirectedUrl(LOGIN));
        navegador.perform(login(cuenta, CLAVE)).andExpect(redirectedUrl(LOGIN + "&err=Credenciales+incorrectas."));
        var pendiente = iniciar(cuenta, CLAVE_NUEVA);
        assertThat(buzon.ultimo().asunto()).isEqualTo("Código de inicio de sesión de My Home");
        navegador.perform(post("/login/codigo").session(pendiente).header("Origin", "http://localhost")
                .param("codigo", buzon.ultimo().codigo())).andExpect(redirectedUrl("/?vista=panel"));
        assertThat(usuarios.findById(cuenta.getIdUsuario()).orElseThrow().getVersionAcceso()).isEqualTo(cuenta.getVersionAcceso() + 1);
        assertThat(consultas.queryForObject("SELECT count(*) FROM restablecimientos_contrasena WHERE usado_en IS NOT NULL", Integer.class)).isEqualTo(1);
        assertThat(consultas.queryForObject("SELECT destino FROM envios_notificacion WHERE estado = 'PENDIENTE'", String.class))
                .isEqualTo(cuenta.getCorreo());
    }

    @Test
    void dosConfirmacionesConcurrentesSoloActualizanUnaVez() throws Exception {
        var cuenta = verificada();
        String token = emitir(cuenta);
        Long permiso = restablecimiento.abrir(token);
        var salida = new CountDownLatch(1);
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var primero = ejecutor.submit(() -> { salida.await(); return restablecimiento.confirmar(permiso, CLAVE_NUEVA, CLAVE_NUEVA); });
            var segundo = ejecutor.submit(() -> { salida.await(); return restablecimiento.confirmar(permiso, CLAVE_NUEVA, CLAVE_NUEVA); });
            salida.countDown();
            assertThat(primero.get(5, TimeUnit.SECONDS) ^ segundo.get(5, TimeUnit.SECONDS)).isTrue();
        }
        assertThat(notificaciones.count()).isEqualTo(1);
        assertThat(usuarios.findById(cuenta.getIdUsuario()).orElseThrow().getVersionAcceso()).isEqualTo(cuenta.getVersionAcceso() + 1);
    }

    @Test
    void verificaOtraVezElCorreoYElVetoAlConfirmar() throws Exception {
        var titular = verificada();
        var sesion = abrir(emitir(titular));
        consultas.update("UPDATE usuarios SET correo = 'nuevo@example.invalid' WHERE id_usuario = ?", titular.getIdUsuario());
        navegador.perform(confirmar(sesion).param("confirmacion", CLAVE_NUEVA)).andExpect(redirectedUrl(INVALIDO));

        var vetada = verificada();
        var pendiente = abrir(emitir(vetada));
        consultas.update("UPDATE usuarios SET vetado_hasta = CURRENT_TIMESTAMP + INTERVAL '1 hour' WHERE id_usuario = ?", vetada.getIdUsuario());
        navegador.perform(confirmar(pendiente).param("confirmacion", CLAVE_NUEVA)).andExpect(redirectedUrl(INVALIDO));
        assertThat(notificaciones.count()).isZero();
    }

    @Test
    void solicitaCsrfInclusoDesdeElMismoOrigen() throws Exception {
        for (String ruta : new String[]{SOLICITUD, ENLACE, NUEVA}) {
            navegador.perform(post(ruta).header("Origin", "http://localhost")).andExpect(status().isForbidden())
                    .andExpect(header().string("Referrer-Policy", "no-referrer")).andExpect(header().string("Cache-Control", "no-store"));
        }
        navegador.perform(get(LOGIN)).andExpect(content().string(containsString("¿Olvidaste tu contraseña?")));
        navegador.perform(post(SOLICITUD).with(csrf()).param("correo", "invalido")).andExpect(status().isBadRequest());
        navegador.perform(post(ENLACE).with(csrf()).queryParam("token", "valor-en-la-url")).andExpect(status().isBadRequest());
    }

    @Test
    void limitaSolicitudesPorIpYCorreoNormalizadoYLimitaValidaciones() throws Exception {
        String direccion = "historial-" + UUID.randomUUID() + "@example.invalid";
        for (int intento = 0; intento < 3; intento++) { solicitar(direccion.toUpperCase(Locale.ROOT), nuevaIp()); }
        procesador.procesar();
        var cuenta = verificada();
        consultas.update("UPDATE usuarios SET correo = ? WHERE id_usuario = ?", direccion, cuenta.getIdUsuario());
        solicitar(direccion, ip);
        procesador.procesar();
        assertThat(buzon.recibidos()).isEmpty();

        var otra = verificada();
        var ipLimitada = nuevaIp();
        for (int intento = 0; intento < 20; intento++) { solicitar("ficticio-" + intento + "@example.invalid", ipLimitada); }
        solicitar(otra.getCorreo(), ipLimitada);
        for (int lote = 0; lote < 5; lote++) { procesador.procesar(); }
        assertThat(buzon.recibidos()).isEmpty();

        String token = emitir(otra);
        for (int intento = 0; intento < 30; intento++) {
            navegador.perform(post(ENLACE).with(csrf()).with(ipLimitada).param("token", "formato-invalido")).andExpect(redirectedUrl(INVALIDO));
        }
        navegador.perform(post(ENLACE).with(csrf()).with(ipLimitada).param("token", token)).andExpect(redirectedUrl(INVALIDO));
        abrir(token);
    }

    @Test
    void falloTemporalDeCorreoReintentaConLaMismaClaveYContenido() throws Exception {
        buzon.responder(HttpStatus.SERVICE_UNAVAILABLE);
        emitir(verificada());
        reloj.avanzar(Duration.ofSeconds(16));
        procesador.procesar();
        assertThat(buzon.recibidos()).hasSize(2).containsOnly(buzon.ultimo());
        abrir(token());
    }

    enum EstadoEnlace { VENCIDO, SUSTITUIDO, CONSUMIDO }

    @ParameterizedTest
    @EnumSource(EstadoEnlace.class)
    void descartaReintentosSiElEnlaceDejoDeServir(EstadoEnlace estado) throws Exception {
        var cuenta = verificada();
        buzon.responder(HttpStatus.SERVICE_UNAVAILABLE);
        String anterior = emitir(cuenta);
        var sesion = abrir(anterior);
        var primerEnvio = buzon.ultimo();
        switch (estado) {
            case VENCIDO -> reloj.avanzar(Duration.ofMinutes(30));
            case SUSTITUIDO -> emitir(cuenta);
            case CONSUMIDO -> navegador.perform(confirmar(sesion).param("confirmacion", CLAVE_NUEVA)).andExpect(redirectedUrl(LOGIN));
        }
        reloj.avanzar(Duration.ofSeconds(16));
        procesador.procesar();
        assertThat(buzon.recibidos()).containsOnlyOnce(primerEnvio);
        navegador.perform(post(ENLACE).with(csrf()).with(ip).param("token", anterior)).andExpect(redirectedUrl(INVALIDO));
        if (estado != EstadoEnlace.CONSUMIDO) {
            navegador.perform(confirmar(sesion).param("confirmacion", CLAVE_NUEVA)).andExpect(redirectedUrl(INVALIDO));
        }
    }

    private Usuario verificada() {
        var cuenta = cuenta("Cuenta de recuperación", "INQUILINO");
        consultas.update("UPDATE usuarios SET correo_verificado_en = CURRENT_TIMESTAMP WHERE id_usuario = ?", cuenta.getIdUsuario());
        return cuenta;
    }

    private String emitir(Usuario cuenta) throws Exception {
        solicitar(cuenta.getCorreo(), ip);
        procesador.procesar();
        return token();
    }

    private String token() {
        var fragmento = TOKEN.matcher(buzon.ultimo().texto());
        if (!fragmento.find()) { throw new IllegalStateException("El correo no contiene el enlace de recuperación."); }
        return fragmento.group(1);
    }

    private void solicitar(String correo, RequestPostProcessor direccion) throws Exception {
        navegador.perform(post(SOLICITUD).with(csrf()).with(direccion).param("correo", correo))
                .andExpect(redirectedUrl(ENVIADA)).andExpect(header().string("Cache-Control", "no-store"));
    }

    private MockHttpSession abrir(String token) throws Exception {
        return sesion(navegador.perform(post(ENLACE).with(csrf()).with(ip).param("token", token))
                .andExpect(redirectedUrl(NUEVA)).andExpect(header().string("Referrer-Policy", "no-referrer")).andReturn());
    }

    private MockHttpServletRequestBuilder confirmar(MockHttpSession sesion) {
        return post(NUEVA).session(sesion).with(csrf()).with(ip).param("nueva", CLAVE_NUEVA);
    }

    private MockHttpServletRequestBuilder login(Usuario cuenta, String clave) {
        return post("/login").with(ip).header("Origin", "http://localhost").param("correo", cuenta.getCorreo()).param("password", clave);
    }

    private MockHttpSession iniciar(Usuario cuenta, String clave) throws Exception {
        return sesion(navegador.perform(login(cuenta, clave)).andExpect(redirectedUrl("/login/codigo")).andReturn());
    }

    private MockHttpSession sesion(MvcResult respuesta) { return (MockHttpSession) respuesta.getRequest().getSession(false); }

    private RequestPostProcessor nuevaIp() {
        final String direccion = "198.51.100." + IPS.incrementAndGet();
        return solicitud -> { solicitud.setRemoteAddr(direccion); return solicitud; };
    }
}
