package pe.utp.myhome;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.alquileres.ServicioAlquileres;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.*;
import pe.utp.myhome.visitas.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class UbicacionesInmueblesTest extends PruebasBackendBase {
    @Autowired private ServicioUbicacionInmueble ubicaciones;
    @Autowired private ServicioInmuebles servicio;
    @Autowired private ServicioVisitas visitas;
    @Autowired private ServicioAlquileres alquileres;
    private Usuario propietario;
    private Usuario administrador;
    private Inmueble inmueble;

    @BeforeEach
    void prepararInmueble() {
        propietario = cuenta("Propietario de ubicación", "PROPIETARIO");
        administrador = cuenta("Revisor de ubicación", "ADMIN");
        inmueble = propiedad(propietario);
    }

    @Test
    void publicaElPuntoElegidoSinSustituirloPorElCentroDeLaZona() throws Exception {
        var datos = datosPublicacion();
        datos.set("latitud", "-11.986");
        datos.set("longitud", "-76.995");
        navegador.perform(post("/publicar").with(como(propietario)).with(csrf()).params(datos))
                .andExpect(status().is3xxRedirection());
        var nuevo = inmuebles.findAll().stream().filter(fila -> !fila.getIdInmueble().equals(inmueble.getIdInmueble())).findFirst().orElseThrow();
        assertThat(nuevo.getLatitud()).isEqualTo(-11.986);
        assertThat(nuevo.getLongitud()).isEqualTo(-76.995);
        assertThat(nuevo.isUbicacionConfirmada()).isTrue();
        assertThat(nuevo.getZonaSjl()).isEqualTo("Campoy");
    }

    @Test
    void exigeCoordenadasYConfirmacionAlPublicarSinInventarUnPunto() throws Exception {
        for (String campo : List.of("latitud", "longitud", "confirmarUbicacion")) {
            var datos = datosPublicacion();
            datos.remove(campo);
            navegador.perform(post("/publicar").with(como(propietario)).with(csrf()).params(datos))
                    .andExpect(status().isBadRequest());
        }
        assertThat(inmuebles.count()).isEqualTo(1);
    }

    @Test
    void confirmarUnaReferenciaAntiguaExigeRevisionYConservaLaVisitaExistente() throws Exception {
        inmueble.setUbicacionConfirmada(false);
        inmuebles.saveAndFlush(inmueble);
        var visitante = cuenta("Visitante de ubicación", "INQUILINO");
        actuarComo(visitante);
        var turno = CalendarioVisitas.ahora().with(TemporalAdjusters.next(DayOfWeek.SATURDAY)).withHour(10).withMinute(30).withSecond(0).withNano(0);
        var cita = visitas.reservar(new DatosReserva(inmueble.getIdInmueble(), "912345678", turno.toString(), "No", "No", 0, "No", 0));
        actuarComo(propietario);
        ubicaciones.actualizar(inmueble.getIdInmueble(), actual().getVersion(), new DatosUbicacion(-11.986, -76.995, true));
        assertThat(actual().isUbicacionConfirmada()).isTrue();
        assertThat(actual().getSelloVerificacion()).isEqualTo("PENDIENTE DE VALIDACIÓN");
        assertThat(new DatosInmuebleVista(actual()).getLatitud()).isNull();
        assertThat(citas.findById(cita.getIdCita()).orElseThrow().getEstadoCita()).isEqualTo(cita.getEstadoCita());
        assertThat(servicio.consultarHistorial(inmueble.getIdInmueble()).eventos()).extracting(EventoAnuncio::getAccion).containsExactly("UBICACION");
        actuarComo(administrador);
        servicio.aprobar(inmueble.getIdInmueble(), null, actual().getVersion());
        assertThat(new DatosInmuebleVista(actual()).getLatitud()).isEqualTo(-11.986);
        String mapa = navegador.perform(get("/?vista=buscar&modo=mapa&zona=Campoy")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(mapa).contains("-11.986", "-76.995");
    }

    @Test
    void unAnuncioHeredadoNoExponeCoordenadasComoSiEstuvieranConfirmadas() throws Exception {
        inmueble.setUbicacionConfirmada(false);
        inmuebles.saveAndFlush(inmueble);
        String mapa = navegador.perform(get("/?vista=buscar&modo=mapa")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(mapa).contains("Ubicación por confirmar").doesNotContain("id=\"datosMapa\"", "-12.0165");
        String formulario = navegador.perform(get("/?vista=ubicacion&inmueble=" + inmueble.getIdInmueble()).with(como(propietario)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(formulario).contains("Ingresar coordenadas manualmente").doesNotContain("value=\"-12.0165\"");
    }

    @Test
    void impideCambiosDeOtraCuentaSinCsrfOConCamposAjenos() throws Exception {
        var ajeno = cuenta("Otro propietario", "PROPIETARIO");
        navegador.perform(post("/inmuebles/ubicacion").with(como(ajeno)).with(csrf())
                        .param("idInmueble", inmueble.getIdInmueble().toString()).param("versionInmueble", actual().getVersion().toString())
                        .param("latitud", "-11.986").param("longitud", "-76.995").param("confirmarUbicacion", "true"))
                .andExpect(status().isNotFound());
        navegador.perform(get("/?vista=ubicacion&inmueble=" + inmueble.getIdInmueble()).with(como(ajeno))).andExpect(status().isNotFound());
        navegador.perform(post("/inmuebles/ubicacion").with(como(propietario))).andExpect(status().isForbidden());
        navegador.perform(post("/inmuebles/ubicacion").with(como(propietario)).with(csrf())
                        .param("ubicacionConfirmada", "true")).andExpect(status().isBadRequest());
        navegador.perform(get("/ubicaciones/buscar?direccion=San+Carlos").with(como(administrador))).andExpect(status().isForbidden());
        navegador.perform(get("/datos/limite-sjl.geojson")).andExpect(status().isOk());
    }

    @Test
    void rechazaPuntosInvalidosSinCambiarElAnuncio() {
        actuarComo(propietario);
        for (DatosUbicacion datos : List.of(new DatosUbicacion(-12.12, -77.03, true),
                new DatosUbicacion(Double.NaN, -76.995, true), new DatosUbicacion(-11.986, Double.POSITIVE_INFINITY, true),
                new DatosUbicacion(-11.986, -76.995, false))) {
            assertThatThrownBy(() -> ubicaciones.actualizar(inmueble.getIdInmueble(), actual().getVersion(), datos))
                    .isInstanceOf(ExcepcionOperacion.class);
        }
        assertThat(actual().getLatitud()).isEqualTo(-12.0165);
        assertThat(movimientos.count()).isZero();
    }

    @Test
    void guardarElMismoPuntoNoRevocaUnaAprobacionNiDuplicaElHistorial() {
        actuarComo(propietario);
        ubicaciones.actualizar(inmueble.getIdInmueble(), actual().getVersion(), new DatosUbicacion(-12.0165, -76.969, true));
        assertThat(ServicioInmuebles.aprobado(actual())).isTrue();
        assertThat(movimientos.count()).isZero();
    }

    @Test
    void lasCorreccionesUsanLaPrimeraReferenciaYAvisanSinMoverLaHora() throws Exception {
        var visitante = cuenta("Visitante de la corrección", "INQUILINO");
        var turno = CalendarioVisitas.ahora().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
                .withHour(10).withMinute(30).withSecond(0).withNano(0);
        var datos = new DatosReserva(inmueble.getIdInmueble(), "912345678", turno.toString(), "No", "No", 0, "No", 0);
        actuarComo(visitante);
        var cita = visitas.reservar(datos);
        actuarComo(propietario);
        String direccion = "Calle ficticia corregida 230";
        ubicaciones.actualizar(inmueble.getIdInmueble(), actual().getVersion(), new DatosUbicacion(-12.0161, -76.969, true, direccion));
        assertThat(actual().getLatitudReferencia()).isEqualTo(-12.0165);
        assertThat(citas.findById(cita.getIdCita()).orElseThrow().getDireccionInmueble()).isEqualTo(cita.getDireccionInmueble());
        actuarComo(visitante);
        assertThatThrownBy(() -> visitas.reservar(datos)).isInstanceOf(ExcepcionOperacion.class)
                .hasMessageContaining("no está habilitado");
        actuarComo(administrador);
        servicio.aprobar(inmueble.getIdInmueble(), null, actual().getVersion());
        var confirmada = citas.findById(cita.getIdCita()).orElseThrow();
        assertThat(confirmada.getDireccionInmueble()).isEqualTo(direccion);
        assertThat(confirmada.getInicioVisita().toInstant()).isEqualTo(turno.toInstant());
        assertThat(confirmada.getEstadoCita()).isEqualTo(cita.getEstadoCita());
        String avisos = navegador.perform(get("/?vista=notificaciones").with(como(visitante))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(avisos).contains("Ubicación de una visita actualizada", direccion, "Ver mis visitas");
        actuarComo(propietario);
        assertThatThrownBy(() -> ubicaciones.actualizar(inmueble.getIdInmueble(), actual().getVersion(),
                new DatosUbicacion(-12.0159, -76.969, true, "Otra dirección ficticia")))
                .isInstanceOf(ExcepcionOperacion.class).hasMessageContaining("50 metros");
        assertThat(actual().getDireccionReferencia()).isEqualTo(direccion);
    }

    @Test
    void unInmuebleAlquiladoNoPermiteCambiarSuUbicacion() {
        inmueble.marcarAlquilado();
        inmuebles.saveAndFlush(inmueble);
        actuarComo(propietario);
        assertThatThrownBy(() -> ubicaciones.actualizar(inmueble.getIdInmueble(), actual().getVersion(), new DatosUbicacion(-11.986, -76.995, true)))
                .isInstanceOf(ExcepcionOperacion.class);
    }

    @Test
    void unaPropuestaPendienteDebeResolverseAntesDeCambiarElPunto() {
        var visitante = cuenta("Interesado con propuesta", "INQUILINO");
        actuarComo(visitante);
        var turno = CalendarioVisitas.ahora().with(TemporalAdjusters.next(DayOfWeek.SATURDAY)).withHour(10).withMinute(30).withSecond(0).withNano(0);
        var cita = visitas.reservar(new DatosReserva(inmueble.getIdInmueble(), "912345678", turno.toString(), "No", "No", 0, "No", 0));
        iniciarVisita(cita);
        actuarComo(propietario);
        var propuesta = alquileres.proponer(cita.getIdCita(), actual().getVersion(), acuerdoDePrueba());
        assertThatThrownBy(() -> ubicaciones.actualizar(inmueble.getIdInmueble(), actual().getVersion(), new DatosUbicacion(-11.986, -76.995, true)))
                .isInstanceOf(ExcepcionOperacion.class).hasMessageContaining("propuesta");
        assertThat(actual().getLatitud()).isEqualTo(-12.0165);
        assertThat(propuestas.findById(propuesta.getIdPropuesta()).orElseThrow().isPendiente()).isTrue();
    }

    @Test
    void dosCambiosSimultaneosNoSobrescribenLaUbicacionDelOtro() throws Exception {
        Long version = actual().getVersion();
        var salida = new CountDownLatch(1);
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var tarea = (java.util.concurrent.Callable<Boolean>) () -> {
                actuarComo(propietario);
                try {
                    if (!salida.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("No se inició la prueba.");
                    ubicaciones.actualizar(inmueble.getIdInmueble(), version, new DatosUbicacion(-12.0163, -76.969, true));
                    return true;
                } catch (ExcepcionOperacion excepcion) {
                    assertThat(excepcion.getEstado().value()).isEqualTo(409);
                    return false;
                } finally { SecurityContextHolder.clearContext(); }
            };
            var primera = ejecutor.submit(tarea);
            var segunda = ejecutor.submit(tarea);
            salida.countDown();
            assertThat(List.of(primera.get(10, TimeUnit.SECONDS), segunda.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
        assertThat(movimientos.count()).isEqualTo(1);
    }

    private Inmueble actual() { return inmuebles.findById(inmueble.getIdInmueble()).orElseThrow(); }
}
