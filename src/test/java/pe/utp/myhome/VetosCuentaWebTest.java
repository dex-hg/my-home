package pe.utp.myhome;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.utp.myhome.alquileres.ServicioAlquileres;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.notificaciones.TipoNotificacion;
import pe.utp.myhome.visitas.CalendarioVisitas;
import pe.utp.myhome.visitas.CitaVisita;
import pe.utp.myhome.visitas.ServicioVisitas;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VetosCuentaWebTest extends PruebasBackendBase {
    private static final String PANEL = "/?vista=admin&seccion=cuentas";
    private static final String RUTA = "/admin/cuentas/accion";
    private static final String MOTIVO = "Motivo privado confirmado para la prueba.";
    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final AtomicInteger DIRECCIONES = new AtomicInteger();
    private final String direccion = "2001:db8:4::" + Integer.toHexString(DIRECCIONES.incrementAndGet());
    @Autowired private ServicioAlquileres alquileres;
    @Autowired private ServicioVisitas visitas;

    @Test
    void desinvitarCierraLaSesionYRecuperaElRolAnterior() throws Exception {
        var principal = designarPrincipal(cuenta("Administrador principal", "ADMIN"));
        var propietaria = cuenta("Propietaria que apoyará en la Mesa", "PROPIETARIO");
        var directa = cuenta("Administradora de alta directa", "ADMIN");
        navegador.perform(accion(principal, propietaria, "CONCEDER")).andExpect(redirectedUrl(detalle(propietaria)));
        var operativa = usuarios.findById(propietaria.getIdUsuario()).orElseThrow();
        assertThat(operativa.getRol()).isEqualTo("ADMIN");
        assertThat(operativa.getRolAnterior()).isEqualTo("PROPIETARIO");
        var sesion = (MockHttpSession) navegador.perform(ingreso(operativa)).andExpect(redirectedUrl("/?vista=admin"))
                .andReturn().getRequest().getSession(false);
        navegador.perform(get("/?vista=admin").session(sesion)).andExpect(status().isOk());
        navegador.perform(accion(principal, operativa, "DESINVITAR")).andExpect(redirectedUrl(detalle(propietaria)));
        navegador.perform(get("/?vista=admin").session(sesion)).andExpect(redirectedUrl("/?vista=login"));
        assertThat(sesion.isInvalid()).isTrue();
        var restaurada = usuarios.findById(propietaria.getIdUsuario()).orElseThrow();
        assertThat(restaurada.getRol()).isEqualTo("PROPIETARIO");
        assertThat(restaurada.getIdRol()).isEqualTo(roles.buscarIdentificador("PROPIETARIO"));
        assertThat(restaurada.getContrasenaHash()).isEqualTo(propietaria.getContrasenaHash());
        navegador.perform(ingreso(restaurada)).andExpect(redirectedUrl("/?vista=panel"));
        navegador.perform(accion(principal, directa, "DESINVITAR")).andExpect(redirectedUrl(detalle(directa)));
        assertThat(usuarios.findById(directa.getIdUsuario()).orElseThrow().getRol()).isEqualTo("INQUILINO");
    }

    @Test
    void protegeAlPrincipalYCompruebaContrasenaPlazoYCsrf() throws Exception {
        var principal = designarPrincipal(cuenta("Administrador principal", "ADMIN"));
        var visitante = cuenta("Inquilina ficticia", "INQUILINO");
        navegador.perform(get(PANEL).param("consulta", "Inquilina").with(como(principal)))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString(visitante.getCorreo())));
        navegador.perform(accion(principal, principal, "DESINVITAR")).andExpect(status().isConflict());
        navegador.perform(veto(principal, principal)).andExpect(status().isConflict());
        navegador.perform(post(RUTA).with(como(principal)).param("cuenta", visitante.getIdUsuario().toString())
                .param("operacion", "VETAR")).andExpect(status().isForbidden());
        navegador.perform(accion(principal, visitante, "VETAR").param("vencimiento", "2020-01-01T12:00")
                .param("motivo", MOTIVO)).andExpect(status().isBadRequest());
        navegador.perform(accion(principal, visitante, "VETAR").param("vencimiento", fechaFutura())
                .param("motivo", "x")).andExpect(status().isBadRequest());
        navegador.perform(postSeguro(RUTA).with(como(principal)).param("cuenta", visitante.getIdUsuario().toString())
                .param("operacion", "VETAR").param("contrasenaActual", "Contraseña equivocada")
                .param("vencimiento", fechaFutura()).param("motivo", MOTIVO)).andExpect(status().isBadRequest());
        assertThat(consultas.queryForObject("SELECT count(*) FROM vetos_cuenta", Integer.class)).isZero();
    }

    @Test
    void vetoOcultaAnunciosYCierraActividadPendienteConAvisosPrivados() throws Exception {
        var principal = designarPrincipal(cuenta("Responsable de la decisión", "ADMIN"));
        var vetada = cuenta("Titular afectada", "PROPIETARIO");
        var visitante = cuenta("Visitante de la titular", "INQUILINO");
        var otroTitular = cuenta("Otro titular", "PROPIETARIO");
        var anuncio = propiedad(vetada);
        anuncio.setTitulo("Vivienda afectada por veto");
        anuncio = inmuebles.saveAndFlush(anuncio);
        var futuraDeTitular = visita(anuncio, visitante, 2);
        var futuraComoVisitante = visita(propiedad(otroTitular), vetada, 3);
        var anterior = visita(anuncio, visitante, -1);
        actuarComo(vetada);
        var pendiente = alquileres.proponer(anterior.getIdCita(), anuncio.getVersion(), acuerdoDePrueba());
        var alquilado = propiedad(vetada);
        var citaAlquiler = visita(alquilado, visitante, -2);
        var aceptada = alquileres.proponer(citaAlquiler.getIdCita(), alquilado.getVersion(), acuerdoDePrueba());
        actuarComo(visitante);
        alquileres.aceptar(aceptada.getIdPropuesta());
        SecurityContextHolder.clearContext();

        assertThat(pagina("/?vista=buscar", null)).contains(anuncio.getTitulo());
        navegador.perform(veto(principal, vetada)).andExpect(redirectedUrl(detalle(vetada)));
        assertThat(pagina("/?vista=buscar", null)).doesNotContain(anuncio.getTitulo());
        assertThat(pagina(detalle(vetada), principal)).contains(MOTIVO, "Vigente", principal.getNombreCompleto());
        for (var esperada : new CitaVisita[]{futuraDeTitular, futuraComoVisitante}) {
            var actual = citas.findById(esperada.getIdCita()).orElseThrow();
            assertThat(actual.getMotivoCancelacion()).isEqualTo("VETO_CUENTA");
            assertThat(actual.getIdCancelador()).isEqualTo(principal.getIdUsuario());
            assertThat(actual.getIdVeto()).isNotNull();
        }
        assertThat(citas.findById(anterior.getIdCita()).orElseThrow().getEstadoCita()).isEqualTo(CitaVisita.CONFIRMADA);
        assertThat(propuestas.findById(pendiente.getIdPropuesta()).orElseThrow().getEstadoVisible())
                .isEqualTo("Retirada por veto de cuenta");
        assertThat(propuestas.findById(aceptada.getIdPropuesta()).orElseThrow().isAceptada()).isTrue();
        assertThat(notificaciones.findAll()).filteredOn(aviso -> aviso.getTipo() == TipoNotificacion.CUENTA_VETADA)
                .singleElement().satisfies(aviso -> {
                    assertThat(aviso.getContenido()).contains(MOTIVO, "hora de Lima");
                    assertThat(aviso.getIdDestinatario()).isEqualTo(vetada.getIdUsuario());
                });
        assertThat(pagina("/?vista=notificaciones", visitante)).contains("Visita cancelada por veto", "Propuesta retirada por veto")
                .doesNotContain(MOTIVO);
        assertThat(pagina("/?vista=agenda", otroTitular)).contains("Cancelada por veto de cuenta").doesNotContain(MOTIVO);
        var respuesta = navegador.perform(ingreso(vetada).accept(MediaType.TEXT_HTML))
                .andExpect(redirectedUrl("/?vista=login")).andExpect(flash().attributeExists("mensajeError")).andReturn();
        assertThat(respuesta.getFlashMap().get("mensajeError").toString()).contains(MOTIVO, "hora de Lima");
        var sinValidar = navegador.perform(postSeguro("/login").param("correo", vetada.getCorreo()).param("password", "Contraseña equivocada"))
                .andExpect(redirectedUrlPattern("/?vista=login&err=*")).andReturn();
        assertThat(sinValidar.getFlashMap().get("mensajeError")).isNull();

        navegador.perform(accion(principal, vetada, "LEVANTAR")).andExpect(redirectedUrl(detalle(vetada)));
        assertThat(pagina(detalle(vetada), principal)).contains("Levantado por " + principal.getNombreCompleto());
        assertThat(pagina("/?vista=buscar", null)).contains(anuncio.getTitulo());
        navegador.perform(ingreso(vetada)).andExpect(redirectedUrl("/?vista=panel"));
        assertThat(pagina("/?vista=miscitas", visitante)).contains("Cancelada por veto de cuenta", "Alquiler confirmado por ambas partes");
        assertThat(propuestas.findById(pendiente.getIdPropuesta()).orElseThrow().isPendiente()).isFalse();
    }

    @Test
    void unaCuentaActivaRecuperaAccesoAlVencerPeroUnaDeshabilitadaConservaSuEstado() throws Exception {
        var principal = designarPrincipal(cuenta("Administrador principal", "ADMIN"));
        var visitante = cuenta("Titular de veto que vence", "INQUILINO");
        var suspendida = cuenta("Cuenta pendiente de recuperación", "PROPIETARIO");
        var anuncio = propiedad(suspendida);
        consultas.update("UPDATE usuarios SET estado_cuenta='REQUIERE_RESTABLECIMIENTO' WHERE id_usuario=?", suspendida.getIdUsuario());
        assertThat(pagina("/?vista=buscar", null)).doesNotContain(anuncio.getTitulo());
        for (Usuario objetivo : new Usuario[]{visitante, suspendida}) {
            navegador.perform(veto(principal, objetivo)).andExpect(redirectedUrl(detalle(objetivo)));
            consultas.update("UPDATE vetos_cuenta SET aplicado_en=?, vence_en=? WHERE id_cuenta=?",
                    OffsetDateTime.now().minusHours(2), OffsetDateTime.now().minusHours(1), objetivo.getIdUsuario());
            consultas.update("UPDATE usuarios SET vetado_hasta=? WHERE id_usuario=?", OffsetDateTime.now().minusHours(1), objetivo.getIdUsuario());
            assertThat(pagina(detalle(objetivo), principal)).contains("Vencido");
        }
        assertThat(pagina("/?vista=buscar", null)).doesNotContain(anuncio.getTitulo());
        navegador.perform(ingreso(visitante)).andExpect(redirectedUrl("/?vista=panel"));
        navegador.perform(ingreso(suspendida)).andExpect(redirectedUrlPattern("/?vista=login&err=*"));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "MYHOME_PRUEBAS_URL", matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/myhome_pruebas")
    void unaReservaConcurrenteConElVetoNuncaQuedaConfirmada() throws Exception {
        var principal = designarPrincipal(cuenta("Principal", "ADMIN"));
        var visitante = cuenta("Visitante de la reserva", "INQUILINO");
        var vetada = cuenta("Titular afectada", "PROPIETARIO");
        var inmueble = propiedad(vetada);
        visita(inmueble, visitante, 2);
        var ahora = CalendarioVisitas.ahora();
        String inicio = visitas.disponibilidad(inmueble, visitante.getIdUsuario(), ahora).getFirst().turnos().getFirst().valor();
        var barrera = new CyclicBarrier(2);
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var reserva = ejecutor.submit(() -> {
                barrera.await(5, TimeUnit.SECONDS);
                return navegador.perform(postSeguro("/visitas/agendar").with(como(visitante))
                                .param("idInmueble", inmueble.getIdInmueble().toString()).param("fechaHoraVisita", inicio)
                                .param("telefonoInquilino", "900000000")).andReturn().getResponse().getStatus();
            });
            var decision = ejecutor.submit(() -> {
                barrera.await(5, TimeUnit.SECONDS);
                return navegador.perform(veto(principal, vetada)).andReturn().getResponse().getStatus();
            });
            assertThat(decision.get(15, TimeUnit.SECONDS)).isEqualTo(302);
            assertThat(reserva.get(15, TimeUnit.SECONDS)).isIn(302, 409);
        }
        assertThat(citas.listarDePropietario(vetada.getIdUsuario())).allMatch(cita -> "VETO_CUENTA".equals(cita.getMotivoCancelacion()));
    }

    private MockHttpServletRequestBuilder veto(Usuario principal, Usuario objetivo) {
        return accion(principal, objetivo, "VETAR").param("vencimiento", fechaFutura()).param("motivo", MOTIVO);
    }

    private MockHttpServletRequestBuilder accion(Usuario principal, Usuario objetivo, String operacion) {
        return postSeguro(RUTA).with(como(principal)).param("cuenta", objetivo.getIdUsuario().toString())
                .param("operacion", operacion).param("contrasenaActual", CLAVE);
    }

    private MockHttpServletRequestBuilder ingreso(Usuario cuenta) {
        return postSeguro("/login").param("correo", cuenta.getCorreo()).param("password", CLAVE);
    }

    private MockHttpServletRequestBuilder postSeguro(String ruta) {
        return post(ruta).with(csrf()).with(peticion -> {
            peticion.setRemoteAddr(direccion);
            return peticion;
        });
    }

    private String detalle(Usuario cuenta) { return PANEL + "&cuenta=" + cuenta.getIdUsuario(); }

    private String pagina(String url, Usuario cuenta) throws Exception {
        var solicitud = get(url);
        if (cuenta != null) { solicitud.with(como(cuenta)); }
        return navegador.perform(solicitud).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String fechaFutura() {
        return DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm").format(OffsetDateTime.now(LIMA).plusDays(1));
    }

    private CitaVisita visita(Inmueble inmueble, Usuario visitante, int dias) {
        var cita = new CitaVisita(inmueble.getIdInmueble(), inmueble.getTitulo(), inmueble.getDireccionReferencia(),
                visitante.getNombreCompleto(), visitante.getDni(), "900000000", visitante.getCorreo(),
                "Sin mascotas", null, CitaVisita.CONFIRMADA);
        cita.setIdInquilino(visitante.getIdUsuario());
        cita.setInicioVisita(OffsetDateTime.now().plusDays(dias));
        return citas.saveAndFlush(cita);
    }
}
