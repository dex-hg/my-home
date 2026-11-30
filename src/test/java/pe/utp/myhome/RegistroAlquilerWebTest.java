package pe.utp.myhome;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import pe.utp.myhome.alquileres.ServicioAlquileres;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.visitas.CalendarioVisitas;
import pe.utp.myhome.visitas.CitaVisita;
import pe.utp.myhome.visitas.DatosReserva;
import pe.utp.myhome.visitas.ServicioVisitas;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RegistroAlquilerWebTest extends PruebasBackendBase {
    @Autowired private ServicioAlquileres alquileres;
    @Autowired private ServicioInmuebles anuncios;
    @Autowired private ServicioVisitas visitas;
    private Usuario propietario;
    private Usuario inquilino;
    private Inmueble inmueble;
    private CitaVisita visita;

    @BeforeEach
    void preparar() {
        propietario = cuenta("Titular del contrato", "PROPIETARIO");
        inquilino = cuenta("Inquilina del contrato", "INQUILINO");
        inmueble = propiedad(propietario);
        visita = visitar(inquilino);
    }

    @Test
    void contratoSoloParaLasDosPartesConDescargaExactaYVersionesSinDuplicar() throws Exception {
        var ajeno = cuenta("Otra cuenta", "INQUILINO");
        var mesa = cuenta("Revisor ajeno al alquiler", "ADMIN");
        Long propuesta = proponer(visita);
        confirmar(propuesta, inquilino);
        String registro = "/?vista=alquiler&propuesta=" + propuesta;
        assertThat(pagina(registro, propietario)).contains("Registro de alquiler", "Activo", acuerdoDePrueba().detalle());
        assertThat(pagina(registro, inquilino)).contains("Adjuntar contrato");
        for (var sinAcceso : new Usuario[]{ajeno, mesa}) {
            navegador.perform(get(registro).with(como(sinAcceso))).andExpect(status().isNotFound());
        }
        byte[] contenido = pdf();
        var archivo = new MockMultipartFile("contrato", "Contrato ficticio.pdf", "application/pdf", contenido);
        navegador.perform(multipart("/alquileres/contratos").file(archivo).with(como(inquilino))
                .param("idPropuesta", propuesta.toString()).header("Origin", "http://localhost")).andExpect(status().isForbidden());
        navegador.perform(multipart("/alquileres/contratos").file(archivo).with(como(mesa)).with(csrf().asHeader())
                .param("idPropuesta", propuesta.toString())).andExpect(status().isNotFound());
        var invalido = new MockMultipartFile("contrato", "Contrato inválido.pdf", "application/pdf", "Archivo falso".getBytes(StandardCharsets.UTF_8));
        navegador.perform(multipart("/alquileres/contratos").file(invalido).with(como(inquilino)).with(csrf().asHeader())
                .param("idPropuesta", propuesta.toString())).andExpect(status().isBadRequest());
        for (var parte : new Usuario[]{inquilino, propietario}) {
            navegador.perform(multipart("/alquileres/contratos").file(archivo).with(como(parte)).with(csrf().asHeader())
                    .param("idPropuesta", propuesta.toString())).andExpect(redirectedUrl(registro));
        }
        Long contrato = consultas.queryForObject("SELECT id_contrato FROM contratos_alquiler", Long.class);
        String descarga = "/alquileres/contrato?idPropuesta=" + propuesta + "&idContrato=" + contrato;
        for (var parte : new Usuario[]{inquilino, propietario}) {
            assertThat(pagina(registro, parte)).contains("Contrato ficticio.pdf", "Versión 1", "Inquilina del contrato", "(Lima)");
            navegador.perform(get(descarga).with(como(parte))).andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "no-store")).andExpect(content().contentType("application/pdf"))
                    .andExpect(header().string("Content-Disposition", startsWith("attachment;"))).andExpect(content().bytes(contenido));
        }
        navegador.perform(get(descarga).with(como(ajeno))).andExpect(status().isNotFound());
        navegador.perform(head(descarga).with(como(mesa))).andExpect(status().isNotFound());
    }

    @Test
    void cierraReabreConAprobacionYAdmiteOtroAlquilerConHistorial() throws Exception {
        var revisor = cuenta("Mesa de revisión", "ADMIN");
        var siguiente = cuenta("Segundo inquilino", "INQUILINO");
        Long anterior = proponer(visita);
        confirmar(anterior, inquilino);
        navegarCierre(anterior, inquilino).andExpect(status().isForbidden());
        actuarComo(revisor);
        anuncios.rechazar(inmueble.getIdInmueble(), "Se requiere actualizar el sustento.");
        navegarCierre(anterior, propietario).andExpect(status().is3xxRedirection());
        assertThat(actual().estaDisponible()).isTrue();
        assertThat(actual().isPausado()).isTrue();
        assertThat(inmuebles.estaPublicado(inmueble.getIdInmueble())).isFalse();
        reactivar().andExpect(status().isConflict());
        actuarComo(revisor);
        anuncios.aprobar(inmueble.getIdInmueble(), "APROBADO");
        assertThat(inmuebles.estaPublicado(inmueble.getIdInmueble())).isFalse();
        reactivar().andExpect(redirectedUrl("/?vista=publicar#publicacion-" + inmueble.getIdInmueble()));
        assertThat(inmuebles.estaPublicado(inmueble.getIdInmueble())).isTrue();
        assertThat(pagina("/?vista=alquiler&propuesta=" + anterior, inquilino))
                .contains("Finalizado por el propietario", "Anuncio reactivado");
        Long nuevo = proponer(visitar(siguiente));
        confirmar(nuevo, siguiente);
        confirmar(anterior, inquilino);
        assertThat(propuestas.findAll()).hasSize(2).allMatch(p -> p.isAceptada());
        assertThat(consultas.queryForList("SELECT estado FROM alquileres ORDER BY id_alquiler", String.class))
                .containsExactly("FINALIZADO", "ACTIVO");
        navegador.perform(get("/").param("vista", "alquiler").param("propuesta", anterior.toString()).with(como(siguiente)))
                .andExpect(status().isNotFound());
    }

    @Test
    void lasPropuestasHeredadasSePuedenConfirmarYCompletarSinInferirFechas() throws Exception {
        Long propuesta = proponer(visita);
        consultas.update("UPDATE propuestas_alquiler SET fecha_inicio=NULL, fecha_fin=NULL, condiciones=NULL WHERE id_propuesta=?", propuesta);
        confirmar(propuesta, inquilino);
        String registro = "/?vista=alquiler&propuesta=" + propuesta;
        assertThat(pagina(registro, propietario)).contains("Pendiente de completar", "Registrar fechas");
        var acuerdo = acuerdoDePrueba();
        navegador.perform(post("/alquileres/fechas").with(como(propietario)).with(csrf())
                .param("idPropuesta", propuesta.toString()).param("fechaInicio", acuerdo.inicio().toString())
                .param("fechaFin", acuerdo.fin().toString())).andExpect(redirectedUrl(registro));
        assertThat(pagina(registro, inquilino)).contains("El propietario completó las fechas").doesNotContain("Registrar fechas");
        navegador.perform(post("/alquileres/fechas").with(como(propietario)).with(csrf())
                .param("idPropuesta", propuesta.toString()).param("fechaInicio", acuerdo.inicio().plusDays(1).toString())
                .param("fechaFin", acuerdo.fin().toString())).andExpect(status().isConflict());
    }

    @Test
    void panelMuestraPropuestasYAlquileresSoloAlInquilino() throws Exception {
        var otraCuenta = cuenta("Inquilino ajeno", "INQUILINO");
        Long propuesta = proponer(visita);
        String enlacePropuesta = "href=\"/?vista=miscitas#propuesta-" + propuesta + "\"";
        String enlaceAlquiler = "href=\"/?vista=alquiler&amp;propuesta=" + propuesta + "\"";
        assertThat(pagina("/?vista=panel", inquilino)).contains("1 por responder", enlacePropuesta)
                .doesNotContain(enlaceAlquiler);
        assertThat(pagina("/?vista=panel", otraCuenta)).doesNotContain(enlacePropuesta);

        confirmar(propuesta, inquilino);
        assertThat(pagina("/?vista=panel", inquilino)).contains("Alquileres en curso", enlaceAlquiler)
                .doesNotContain(enlacePropuesta);
        assertThat(pagina("/?vista=panel", otraCuenta)).doesNotContain(enlaceAlquiler);
        assertThat(pagina("/?vista=miscitas", inquilino)).contains("Alquiler en curso");

        navegarCierre(propuesta, propietario).andExpect(status().is3xxRedirection());
        assertThat(pagina("/?vista=panel", inquilino)).doesNotContain("Alquileres en curso", enlaceAlquiler);
        assertThat(pagina("/?vista=miscitas", inquilino)).contains("Alquiler finalizado", enlaceAlquiler);
        assertThat(pagina("/?vista=agenda", propietario)).contains("Alquiler finalizado", enlaceAlquiler);

        consultas.update("DELETE FROM alquileres WHERE id_propuesta = ?", propuesta);
        assertThat(pagina("/?vista=miscitas", inquilino)).contains("Alquiler confirmado por ambas partes")
                .doesNotContain("Alquiler finalizado", enlaceAlquiler);
    }

    @Test
    void exigeLasFechasYCondicionesAntesDeCrearUnaPropuestaNueva() throws Exception {
        navegador.perform(post("/alquileres/proponer").with(como(propietario)).with(csrf())
                        .param("idCita", visita.getIdCita().toString()).param("versionInmueble", actual().getVersion().toString()))
                .andExpect(status().isBadRequest());
        assertThat(propuestas.count()).isZero();
    }

    private byte[] pdf() throws Exception {
        var salida = new ByteArrayOutputStream();
        try (var documento = new PDDocument()) {
            documento.addPage(new PDPage());
            documento.save(salida);
        }
        return salida.toByteArray();
    }

    private CitaVisita visitar(Usuario persona) {
        actuarComo(persona);
        var turno = CalendarioVisitas.ahora().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
                .withHour(10).withMinute(30).withSecond(0).withNano(0);
        return iniciarVisita(visitas.reservar(new DatosReserva(inmueble.getIdInmueble(), "999111222", turno.toString(),
                "No", "No", 0, "No", 0)));
    }

    private Long proponer(CitaVisita cita) {
        actuarComo(propietario);
        return alquileres.proponer(cita.getIdCita(), actual().getVersion(), acuerdoDePrueba()).getIdPropuesta();
    }

    private void confirmar(Long propuesta, Usuario persona) {
        actuarComo(persona);
        alquileres.aceptar(propuesta);
    }

    private Inmueble actual() { return inmuebles.findById(inmueble.getIdInmueble()).orElseThrow(); }

    private ResultActions navegarCierre(Long propuesta, Usuario cuenta) throws Exception {
        return navegador.perform(post("/alquileres/finalizar").with(como(cuenta)).with(csrf()).param("idPropuesta", propuesta.toString()));
    }

    private ResultActions reactivar() throws Exception {
        return navegador.perform(post("/inmuebles/vigencia").with(como(propietario)).with(csrf())
                .param("idInmueble", inmueble.getIdInmueble().toString()).param("versionInmueble", actual().getVersion().toString())
                .param("operacion", "REACTIVAR").param("regreso", "publicar"));
    }

    private String pagina(String ruta, Usuario persona) throws Exception {
        return navegador.perform(get(ruta).with(como(persona))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
