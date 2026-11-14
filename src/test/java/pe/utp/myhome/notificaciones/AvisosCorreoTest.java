package pe.utp.myhome.notificaciones;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pe.utp.myhome.PruebasBackendBase;
import pe.utp.myhome.correo.CapturaCorreoPruebas;
import pe.utp.myhome.correo.CapturaCorreoPruebas.BuzonPruebas;
import pe.utp.myhome.correo.CapturaCorreoPruebas.RelojPruebas;
import pe.utp.myhome.cuenta.Usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named = "MYHOME_PRUEBAS_URL", matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/myhome_pruebas")
@Import(CapturaCorreoPruebas.class)
@TestPropertySource(properties = "myhome.correo.intervalo-avisos=PT1H")
class AvisosCorreoTest extends PruebasBackendBase {
    @Autowired private ServicioNotificaciones avisos;
    @Autowired private ProcesadorCorreoNotificaciones procesador;
    @Autowired private ServicioEnviosNotificacion envios;
    @Autowired private BuzonPruebas buzon;
    @Autowired private RelojPruebas reloj;
    @Autowired private PlatformTransactionManager transacciones;

    @BeforeEach
    void preparar() { buzon.limpiar(); reloj.reiniciar(); }

    @Test
    void seRequiereCorreoVerificadoYSeRespetaCadaCategoria() throws Exception {
        var cuenta = cuenta("Propietario de avisos", "PROPIETARIO");
        navegador.perform(post("/cuenta/avisos-correo").with(como(cuenta)).header("Origin", "http://localhost")
                .param("visitas", "true")).andExpect(status().isConflict());
        activarAvisosVisitas(cuenta);
        var inmueble = propiedad(cuenta);
        guardar(cuenta, TipoNotificacion.VISITA_RESERVADA, 101L, null);
        guardar(cuenta, TipoNotificacion.ANUNCIO_APROBADO, 201L, inmueble.getIdInmueble());
        guardar(cuenta, TipoNotificacion.PROPUESTA_RECIBIDA, 301L, null);
        guardar(cuenta, TipoNotificacion.VISITA_RESERVADA, 101L, null);
        reloj.avanzar(Duration.ofSeconds(1));
        procesador.procesar();
        assertThat(notificaciones.count()).isEqualTo(3);
        assertThat(buzon.recibidos()).hasSize(1);
        assertThat(buzon.ultimo().destinatario()).isEqualTo(cuenta.getCorreo());
        assertThat(buzon.ultimo().asunto()).contains("Nueva visita reservada");
        assertThat(buzon.ultimo().texto()).doesNotContain("Detalle interno");
    }

    @Test
    void unaTransaccionRevertidaNoDejaEnviosYLasSuscripcionesSeRevalidan() throws Exception {
        var cuenta = cuenta("Titular de avisos", "PROPIETARIO");
        activarAvisosVisitas(cuenta);
        new TransactionTemplate(transacciones).executeWithoutResult(estado -> {
            avisos.registrar(cuenta.getIdUsuario(), TipoNotificacion.VISITA_RESERVADA, 101L, "Detalle interno");
            estado.setRollbackOnly();
        });
        assertThat(notificaciones.count()).isZero();
        assertThat(consultas.queryForObject("SELECT count(*) FROM envios_notificacion", Integer.class)).isZero();
        guardar(cuenta, TipoNotificacion.VISITA_RESERVADA, 102L, null);
        navegador.perform(post("/cuenta/avisos-correo").with(como(cuenta)).header("Origin", "http://localhost"))
                .andExpect(redirectedUrl("/?vista=cuenta#avisos-correo"));
        reloj.avanzar(Duration.ofSeconds(1));
        procesador.procesar();
        assertThat(buzon.recibidos()).isEmpty();
        assertThat(consultas.queryForObject("SELECT estado FROM envios_notificacion", String.class)).isEqualTo("OMITIDO");
        assertThat(notificaciones.count()).isEqualTo(1);
    }

    @Test
    void elEnvioReintentaConLaMismaClaveYSeDetieneEnCuatroIntentos() throws Exception {
        var cuenta = cuenta("Titular de avisos", "PROPIETARIO");
        activarAvisosVisitas(cuenta);
        guardar(cuenta, TipoNotificacion.VISITA_RESERVADA, 101L, null);
        reloj.avanzar(Duration.ofSeconds(1));
        for (int intento = 0; intento < 4; intento++) {
            buzon.responder(HttpStatus.SERVICE_UNAVAILABLE);
            procesador.procesar();
            reloj.avanzar(Duration.ofMinutes(5));
        }
        procesador.procesar();
        assertThat(buzon.recibidos()).hasSize(4).extracting(CapturaCorreoPruebas.Mensaje::clave).containsOnly(buzon.ultimo().clave());
        assertThat(consultas.queryForObject("SELECT estado FROM envios_notificacion", String.class)).isEqualTo("FALLIDO");
    }

    @Test
    void trabajadoresConcurrentesNoTomanElMismoAvisoYUnReintentoPuedeCompletarlo() throws Exception {
        var cuenta = cuenta("Titular de avisos", "PROPIETARIO");
        activarAvisosVisitas(cuenta);
        guardar(cuenta, TipoNotificacion.VISITA_RESERVADA, 101L, null);
        reloj.avanzar(Duration.ofSeconds(1));
        var salida = new CountDownLatch(1);
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var primero = ejecutor.submit(() -> { salida.await(); return envios.tomar(); });
            var segundo = ejecutor.submit(() -> { salida.await(); return envios.tomar(); });
            salida.countDown();
            var uno = primero.get(5, TimeUnit.SECONDS);
            var dos = segundo.get(5, TimeUnit.SECONDS);
            assertThat((uno == null) ^ (dos == null)).isTrue();
        }
        reloj.avanzar(Duration.ofMinutes(2));
        procesador.procesar();
        assertThat(buzon.recibidos()).hasSize(1);
        assertThat(consultas.queryForObject("SELECT estado FROM envios_notificacion", String.class)).isEqualTo("ENVIADO");
    }

    @Test
    void enlaceRequiereSesionYValidaQueElAvisoPertenezcaALaCuenta() throws Exception {
        var propietario = cuenta("Titular de avisos", "PROPIETARIO");
        var ajeno = cuenta("Otra persona", "PROPIETARIO");
        activarAvisosVisitas(propietario);
        guardar(propietario, TipoNotificacion.VISITA_RESERVADA, 101L, null);
        reloj.avanzar(Duration.ofSeconds(1));
        procesador.procesar();
        Long id = notificaciones.findAll().getFirst().getIdNotificacion();
        String enlace = "/notificaciones/enlace?id=" + id;
        assertThat(buzon.ultimo().texto()).contains("http://127.0.0.1:9010" + enlace);
        navegador.perform(get(enlace)).andExpect(redirectedUrl("/?vista=login&aviso=" + id));
        navegador.perform(get(enlace).with(como(ajeno))).andExpect(status().isNotFound());
        var acceso = navegador.perform(post("/login").header("Origin", "http://localhost")
                .param("correo", propietario.getCorreo()).param("password", CLAVE).param("aviso", id.toString()))
                .andExpect(redirectedUrl(enlace)).andReturn();
        navegador.perform(get(enlace).session((MockHttpSession) acceso.getRequest().getSession(false)))
                .andExpect(redirectedUrl("/?vista=agenda#visita-101"));
        assertThat(notificaciones.findById(id).orElseThrow().isLeida()).isFalse();
    }

    private void activarAvisosVisitas(Usuario cuenta) throws Exception {
        consultas.update("UPDATE usuarios SET correo_verificado_en = CURRENT_TIMESTAMP WHERE id_usuario = ?", cuenta.getIdUsuario());
        navegador.perform(post("/cuenta/avisos-correo").with(como(cuenta)).header("Origin", "http://localhost")
                .param("visitas", "true")).andExpect(redirectedUrl("/?vista=cuenta#avisos-correo"));
    }

    private void guardar(Usuario usuario, TipoNotificacion tipo, Long referencia, Long inmueble) {
        new TransactionTemplate(transacciones).executeWithoutResult(estado ->
                avisos.registrar(usuario.getIdUsuario(), tipo, referencia, inmueble, "Detalle interno"));
    }
}
