package pe.utp.myhome;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.inmuebles.TipoVivienda;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class FichaViviendaWebTest extends PruebasBackendBase {
    @Autowired private ServicioInmuebles anuncios;

    @Test
    void cuartoTemporalPublicaCostosYSeFiltraIgualEnListaYMapa() throws Exception {
        var propietario = cuenta("Titular del cuarto", "PROPIETARIO");
        var datos = datosPublicacion();
        datos.set("titulo", "Cuarto temporal cerca de Campoy");
        datos.set("tipoOperacion", "Alquiler Temporal");
        datos.set("precioMensualSoles", "850.00");
        datos.set("garantiaSoles", "500.00");
        datos.set("areaM2", "9");
        datos.set("habitaciones", "1");
        datos.set("ficha.tipoVivienda", "CUARTO");
        datos.set("ficha.banoCuarto", "COMPARTIDO");
        datos.set("ficha.espaciosCompartidos", "Cocina y lavandería");
        datos.set("ficha.banos", "1");
        datos.set("ficha.mantenimientoSoles", "80");
        datos.set("ficha.adelantoSoles", "425");
        datos.set("ficha.cobroAgua", "INCLUIDO");
        datos.set("ficha.cobroLuz", "CONSUMO");
        datos.set("ficha.cobroInternet", "FIJO");
        datos.set("ficha.importeInternet", "45.25");
        datos.set("ficha.cobroGas", "NO_APLICA");
        datos.set("ficha.fechaDisponible", "2032-11-29");
        String formulario = pagina(get("/?vista=publicar&nuevo=true").with(como(propietario)));
        assertThat(formulario).contains("Tipo de vivienda", "Alquiler temporal", "data-minimo-area=\"5\"", "Mantenimiento mensual");
        navegador.perform(post("/publicar").with(como(propietario)).with(csrf()).params(datos))
                .andExpect(redirectedUrl("/?vista=publicar"));
        var cuarto = inmuebles.findAll().getFirst();
        assertThat(cuarto.tipoVivienda()).isEqualTo(TipoVivienda.CUARTO);
        assertThat(cuarto.getTipoOperacion()).isEqualTo("Alquiler Temporal");
        assertThat(pagina(get("/?vista=buscar"))).doesNotContain(cuarto.getTitulo());
        actuarComo(cuenta("Mesa de validación", "ADMIN"));
        anuncios.aprobar(cuarto.getIdInmueble(), null);
        String filtro = "/?vista=buscar&tipoVivienda=CUARTO&tipoOp=Alquiler%20Temporal";
        String lista = pagina(get(java.net.URI.create(filtro)));
        assertThat(lista).contains(cuarto.getTitulo(), "Costo mensual fijo", "S/ 975.25", "Desembolso inicial", "S/ 925.00");
        assertThat(pagina(get(java.net.URI.create(filtro + "&modo=mapa")))).contains(cuarto.getTitulo(), "id=\"datosMapa\"");
        assertThat(pagina(get("/?vista=buscar&tipoVivienda=DEPARTAMENTO&modo=mapa"))).doesNotContain(cuarto.getTitulo());
        assertThat(pagina(get("/?vista=buscar&tipoVivienda=CUARTO&tipoOp=Alquiler"))).doesNotContain(cuarto.getTitulo());
        String ficha = pagina(get("/?vista=buscar&inmueble=" + cuarto.getIdInmueble() + "&accion=ficha"));
        assertThat(ficha).contains("S/ 850.00", "S/ 975.25", "S/ 925.00", "Baño del cuarto", "Compartido", "Cocina y lavandería",
                "29 de noviembre de 2032", "Según consumo", "Incluido en la renta");
    }

    @Test
    void heredadoDistingueImportesYPermiteCompletarSinInventarCobros() throws Exception {
        var propietario = cuenta("Titular del anuncio heredado", "PROPIETARIO");
        var heredado = propiedad(propietario);
        String ficha = pagina(get("/?vista=buscar&inmueble=" + heredado.getIdInmueble() + "&accion=ficha"));
        assertThat(ficha).contains("Desde S/ 1,000.00", "Por confirmar", "Disponible para mudarse desde");
        navegador.perform(editar(propietario, heredado).param("ficha.mantenimientoSoles", "0").param("ficha.adelantoSoles", "0"))
                .andExpect(redirectedUrl("/?vista=publicar"));
        var guardado = buscar(heredado);
        assertThat(guardado.getSelloVerificacion()).isEqualTo(heredado.getSelloVerificacion());
        assertThat(guardado.getFichaVivienda().mantenimientoSoles()).isZero();
        assertThat(guardado.tipoVivienda()).isNull();
        assertThat(guardado.getVersion()).isGreaterThan(heredado.getVersion());
        navegador.perform(editar(propietario, heredado).param("ficha.adelantoSoles", "100"))
                .andExpect(status().isConflict());
    }

    @Test
    void cambiosFisicosVuelvenALaMesaYLaEdicionExigePertenencia() throws Exception {
        var titular = cuenta("Titular de la ficha", "PROPIETARIO");
        var otro = cuenta("Otro propietario", "PROPIETARIO");
        var vivienda = propiedad(titular);
        String ruta = "/?vista=datos-anuncio&inmueble=" + vivienda.getIdInmueble();
        navegador.perform(get(ruta).with(como(otro))).andExpect(status().isNotFound());
        navegador.perform(editar(otro, vivienda).param("ficha.tipoVivienda", "DEPARTAMENTO")).andExpect(status().isNotFound());
        assertThat(pagina(get(ruta).with(como(titular)))).contains("Editar ficha del anuncio", "Guardar ficha");
        navegador.perform(editar(titular, vivienda).param("ficha.tipoVivienda", "DEPARTAMENTO"))
                .andExpect(redirectedUrl("/?vista=publicar"));
        var actualizado = buscar(vivienda);
        assertThat(actualizado.tipoVivienda()).isEqualTo(TipoVivienda.DEPARTAMENTO);
        assertThat(actualizado.getSelloVerificacion()).isEqualTo("PENDIENTE DE VALIDACIÓN");
        assertThat(actualizado.getRevisionCotejo()).isGreaterThan(vivienda.getRevisionCotejo());
        assertThat(pagina(get("/?vista=buscar"))).doesNotContain(vivienda.getTitulo());
        assertThat(pagina(get("/?vista=admin").with(como(cuenta("Mesa", "ADMIN")))))
                .contains("Tipo de vivienda", "Departamento", vivienda.getTitulo());
    }

    @Test
    void validaAreaBanoEImportesAntesDeEscribir() throws Exception {
        var titular = cuenta("Fecha e importes", "PROPIETARIO");
        var datos = datosPublicacion();
        datos.set("ficha.tipoVivienda", "CUARTO");
        datos.set("habitaciones", "1");
        datos.set("areaM2", "4");
        publicarInvalido(titular, datos);
        datos.set("areaM2", "5");
        publicarInvalido(titular, datos);
        datos.set("ficha.banoCuarto", "PRIVADO");
        datos.set("ficha.espaciosCompartidos", "Ninguno");
        datos.set("ficha.mantenimientoSoles", "-1");
        publicarInvalido(titular, datos);
        datos.set("ficha.mantenimientoSoles", "12.345");
        publicarInvalido(titular, datos);
        datos.set("ficha.mantenimientoSoles", "12.35");
        datos.set("ficha.cobroAgua", "FIJO");
        publicarInvalido(titular, datos);
        datos.set("ficha.cobroAgua", "CONSUMO");
        datos.set("ficha.importeAgua", "10");
        publicarInvalido(titular, datos);
        assertThat(inmuebles.count()).isZero();
    }

    private void publicarInvalido(Usuario titular, org.springframework.util.MultiValueMap<String, String> datos) throws Exception {
        navegador.perform(post("/publicar").with(como(titular)).with(csrf()).params(datos))
                .andExpect(status().isBadRequest());
    }

    private MockHttpServletRequestBuilder editar(Usuario titular, Inmueble vivienda) {
        return post("/inmuebles/datos-ficha").with(como(titular)).with(csrf())
                .param("idInmueble", vivienda.getIdInmueble().toString()).param("versionInmueble", vivienda.getVersion().toString())
                .param("areaM2", vivienda.getAreaM2().toString()).param("habitaciones", vivienda.getHabitaciones().toString());
    }

    private Inmueble buscar(Inmueble vivienda) { return inmuebles.findById(vivienda.getIdInmueble()).orElseThrow(); }

    private String pagina(MockHttpServletRequestBuilder solicitud) throws Exception {
        return navegador.perform(solicitud).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
