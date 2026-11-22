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
import pe.utp.myhome.catalogo.ProcesadorCoincidencias;
import pe.utp.myhome.correo.CapturaCorreoPruebas;
import pe.utp.myhome.correo.CapturaCorreoPruebas.BuzonPruebas;
import pe.utp.myhome.correo.CapturaCorreoPruebas.RelojPruebas;
import pe.utp.myhome.cuenta.Usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named = "MYHOME_PRUEBAS_URL", matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/myhome_pruebas")
@Import(CapturaCorreoPruebas.class)
@TestPropertySource(properties = {"myhome.correo.intervalo-avisos=PT1H", "myhome.correo.soporte=soporte@example.invalid"})
class AvisosCorreoTest extends PruebasBackendBase {
    @Autowired private ServicioNotificaciones avisos;
    @Autowired private ProcesadorCorreoNotificaciones procesador;
    @Autowired private ServicioEnviosNotificacion envios;
    @Autowired private BuzonPruebas buzon;
    @Autowired private RelojPruebas reloj;
    @Autowired private PlatformTransactionManager transacciones;
    @Autowired private ProcesadorCoincidencias coincidencias;

    @BeforeEach
    void preparar() { buzon.limpiar(); reloj.reiniciar(); }

    @Test
    void dosBusquedasCoincidentesEncolanUnSoloCorreoYElEnlaceEsPrivado() throws Exception {
        var interesada = cuenta("Suscriptora de coincidencias", "INQUILINO");
        var titular = cuenta("Titular del anuncio coincidente", "PROPIETARIO");
        var anuncio = propiedad(titular);
        activarCorreoDeBusquedas(interesada);
        guardarBusqueda(interesada, "Campoy", "/?vista=buscar&zona=Campoy");
        guardarBusqueda(interesada, "Presupuesto", "/?vista=buscar&presupuestoMax=1200&habitaciones=2");
        coincidencias.procesar();
        coincidencias.procesar();

        var aviso = notificaciones.findAll().getFirst();
        assertThat(notificaciones.count()).isEqualTo(1);
        assertThat(aviso.getTipo()).isEqualTo(TipoNotificacion.COINCIDENCIA_BUSQUEDA);
        assertThat(aviso.getContenido()).contains("2 de tus búsquedas");
        reloj.avanzar(Duration.ofSeconds(1));
        procesador.procesar();
        assertThat(buzon.recibidos()).hasSize(1);
        assertThat(buzon.ultimo().texto()).contains("2 de tus búsquedas",
                "/notificaciones/enlace?id=" + aviso.getIdNotificacion());
        navegador.perform(get("/notificaciones/enlace").param("id", aviso.getIdNotificacion().toString()).with(como(interesada)))
                .andExpect(redirectedUrl("/?vista=buscar&inmueble=" + anuncio.getIdInmueble() + "&accion=ficha"));
        navegador.perform(get("/notificaciones/enlace").param("id", aviso.getIdNotificacion().toString()).with(como(titular)))
                .andExpect(status().isNotFound());
    }

    @Test
    void elCorreoSeOmiteSiYaNoEstaPublicadoONoHayBusquedaActiva() throws Exception {
        var primera = cuenta("Suscriptora primera", "INQUILINO");
        var segunda = cuenta("Suscriptora segunda", "INQUILINO");
        var titular = cuenta("Titular de anuncios", "PROPIETARIO");
        var anuncio = propiedad(titular);
        var otro = propiedad(titular);
        otro.setZonaSjl("Bayóvar");
        inmuebles.saveAndFlush(otro);
        activarCorreoDeBusquedas(primera);
        activarCorreoDeBusquedas(segunda);
        guardarBusqueda(primera, "Para pausar", "/?vista=buscar&zona=Campoy");
        guardarBusqueda(segunda, "Para desactivar", "/?vista=buscar&zona=Bay%C3%B3var");
        coincidencias.procesar();
        anuncio.marcarAlquilado();
        inmuebles.saveAndFlush(anuncio);
        Long id = consultas.queryForObject("SELECT id_busqueda FROM busquedas_guardadas WHERE id_cuenta=?", Long.class, segunda.getIdUsuario());
        navegador.perform(post("/busquedas/alertas").with(como(segunda)).with(csrf())
                .param("idBusqueda", id.toString()).param("alertas", "false")).andExpect(redirectedUrl("/?vista=busquedas"));
        reloj.avanzar(Duration.ofSeconds(1));
        procesador.procesar();
        procesador.procesar();
        assertThat(buzon.recibidos()).isEmpty();
        assertThat(consultas.queryForList("SELECT estado FROM envios_notificacion", String.class))
                .containsExactlyInAnyOrder("OMITIDO", "OMITIDO");
    }

    private void activarCorreoDeBusquedas(Usuario cuenta) throws Exception {
        consultas.update("UPDATE usuarios SET correo_verificado_en = CURRENT_TIMESTAMP WHERE id_usuario = ?", cuenta.getIdUsuario());
        navegador.perform(post("/cuenta/avisos-correo").with(como(cuenta)).header("Origin", "http://localhost")
                .param("busquedas", "true")).andExpect(redirectedUrl("/?vista=cuenta#avisos-correo"));
    }

    private void guardarBusqueda(Usuario cuenta, String nombre, String ruta) throws Exception {
        navegador.perform(post("/busquedas/guardar").with(como(cuenta)).with(csrf())
                .param("nombre", nombre).param("ruta", ruta).param("alertas", "true"))
                .andExpect(redirectedUrl("/?vista=busquedas"));
    }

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
        assertThat(buzon.ultimo().asunto()).isEqualTo("Tienes una nueva visita agendada");
        assertThat(buzon.ultimo().texto()).doesNotContain("Detalle interno");
        assertThat(buzon.ultimo().html()).contains("Abrir mi agenda").doesNotContain("Detalle interno");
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
        guardar(cuenta, TipoNotificacion.VISITA_RESERVADA, 101L, null, "21/11/2026 a las 14:30");
        reloj.avanzar(Duration.ofSeconds(1));
        for (int intento = 0; intento < 4; intento++) {
            buzon.responder(HttpStatus.SERVICE_UNAVAILABLE);
            procesador.procesar();
            consultas.update("UPDATE envios_notificacion SET detalle_correo = 'Detalle cambiado'");
            reloj.avanzar(Duration.ofMinutes(5));
        }
        procesador.procesar();
        assertThat(buzon.recibidos()).hasSize(4).containsOnly(buzon.ultimo());
        assertThat(buzon.ultimo().texto()).contains("21/11/2026 a las 14:30 (hora de Lima)", "Abrir mi agenda");
        assertThat(buzon.ultimo().html()).contains("21/11/2026 a las 14:30 (hora de Lima)", "Abrir mi agenda");
        assertThat(consultas.queryForObject("SELECT version_plantilla FROM envios_notificacion", Integer.class)).isEqualTo(1);
        assertThat(consultas.queryForObject("SELECT estado FROM envios_notificacion", String.class)).isEqualTo("FALLIDO");
    }

    @Test
    void conservaFormatoYClaveDeAvisosIntentadosAntesDeLasPlantillas() throws Exception {
        var cuenta = cuenta("Titular de avisos", "PROPIETARIO");
        activarAvisosVisitas(cuenta);
        guardar(cuenta, TipoNotificacion.VISITA_RESERVADA, 101L, null);
        consultas.update("UPDATE envios_notificacion SET intentos = 1");
        String clave = consultas.queryForObject("SELECT clave_envio::text FROM envios_notificacion", String.class);
        Long id = notificaciones.findAll().getFirst().getIdNotificacion();
        reloj.avanzar(Duration.ofSeconds(1));
        procesador.procesar();

        assertThat(buzon.ultimo().clave()).isEqualTo("aviso/" + clave);
        assertThat(buzon.ultimo().asunto()).isEqualTo("Nueva visita reservada | My Home");
        assertThat(buzon.ultimo().texto()).isEqualTo("Nueva visita reservada\n\nInicia sesión en My Home para ver el detalle.\n"
                + "http://127.0.0.1:9010/notificaciones/enlace?id=" + id);
        assertThat(buzon.ultimo().html()).isNull();
        assertThat(consultas.queryForObject("SELECT version_plantilla FROM envios_notificacion", Integer.class)).isZero();
    }

    @Test
    void protegeElDetalleDelExpedienteYEscapaElTituloPublicadoYElMotivoDelVeto() throws Exception {
        var cuenta = cuenta("Titular de avisos", "PROPIETARIO");
        activarAvisosVisitas(cuenta);
        consultas.update("UPDATE usuarios SET avisos_correo = 2 WHERE id_usuario = ?", cuenta.getIdUsuario());
        Long inmueble = propiedad(cuenta).getIdInmueble();
        guardar(cuenta, TipoNotificacion.ANUNCIO_APROBADO, 201L, inmueble, "Vivienda <amplia> & luminosa");
        guardar(cuenta, TipoNotificacion.ANUNCIO_RECHAZADO, 202L, inmueble);
        new TransactionTemplate(transacciones).executeWithoutResult(estado -> avisos.registrar(cuenta.getIdUsuario(),
                TipoNotificacion.CUENTA_VETADA, 301L, "Veto hasta el 21/11/2026 a las 18:30 (hora de Lima). Motivo: <motivo> & revisión"));
        reloj.avanzar(Duration.ofSeconds(1));
        procesador.procesar();

        assertThat(buzon.recibidos()).hasSize(3);
        var aprobado = buzon.recibidos().getFirst();
        assertThat(aprobado.texto()).contains("Vivienda <amplia> & luminosa", "Ver mi publicación").doesNotContain("Detalle interno");
        assertThat(aprobado.html()).contains("Vivienda &lt;amplia&gt; &amp; luminosa", "Ver mi publicación").doesNotContain("<amplia>");
        var rechazado = buzon.recibidos().get(1);
        assertThat(rechazado.texto()).doesNotContain("Detalle interno");
        assertThat(rechazado.html()).doesNotContain("Detalle interno");
        var veto = buzon.ultimo();
        assertThat(veto.texto()).contains("Motivo: <motivo> & revisión", "hora de Lima", "mailto:soporte@example.invalid");
        assertThat(veto.html()).contains("Motivo: &lt;motivo&gt; &amp; revisión", "hora de Lima", "mailto:soporte@example.invalid")
                .doesNotContain("<motivo>");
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
        guardar(usuario, tipo, referencia, inmueble, null);
    }

    private void guardar(Usuario usuario, TipoNotificacion tipo, Long referencia, Long inmueble, String detalle) {
        new TransactionTemplate(transacciones).executeWithoutResult(estado ->
                avisos.registrar(usuario.getIdUsuario(), tipo, referencia, inmueble, "Detalle interno", detalle));
    }
}
