package pe.utp.myhome;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class FavoritosWebTest extends PruebasBackendBase {
    private static final String LISTA = "/?vista=favoritos";
    private static final String COMPARADOR = "/?vista=comparar";
    private static final String DESCARGA = "/favoritos/comparar.pdf";

    @Test
    void vuelveALaBusquedaOFichaTrasElIngresoYGuardaPorCuentaEntreSesiones() throws Exception {
        var titular = cuenta("Titular del inmueble", "PROPIETARIO");
        var interesado = cuenta("Primer favorito", "INQUILINO");
        var otraCuenta = cuenta("Otra cuenta", "INQUILINO");
        var inmueble = propiedad(titular);
        String busqueda = "/?vista=buscar&zona=Campoy&modo=mapa";
        String ficha = busqueda + "&inmueble=" + inmueble.getIdInmueble() + "&accion=ficha";
        assertThat(pagina(get(busqueda))).contains("Inicia sesión para guardar", "regreso=");
        assertThat(pagina(get(ficha))).contains("Inicia sesión para guardar", "regreso=");
        assertThat(pagina(get("/?vista=panel").with(como(interesado)))).contains("Favoritos");
        for (String regreso : new String[]{busqueda, ficha}) {
            var ingreso = ingresar(interesado, regreso);
            var sesion = sesion(ingreso);
            navegador.perform(cambiar(inmueble, true).session(sesion).param("regreso", regreso)).andExpect(redirectedUrl(regreso));
            assertThat(pagina(get(regreso).session(sesion))).contains("Quitar de favoritos", "aria-pressed=\"true\"");
        }
        assertThat(consultas.queryForObject("SELECT count(*) FROM favoritos_inmueble", Integer.class)).isEqualTo(1);
        var siguiente = sesion(ingresar(interesado, "/?vista=panel"));
        assertThat(pagina(get(LISTA).session(siguiente))).contains(inmueble.getTitulo(), "Ver ficha", "Quitar de favoritos");
        assertThat(pagina(get(LISTA).with(como(otraCuenta)))).doesNotContain(inmueble.getTitulo());
        navegador.perform(cambiar(inmueble, false).with(como(otraCuenta))).andExpect(redirectedUrl(LISTA));
        assertThat(consultas.queryForObject("SELECT count(*) FROM favoritos_inmueble", Integer.class)).isEqualTo(1);
        navegador.perform(cambiar(inmueble, false).session(siguiente)).andExpect(redirectedUrl(LISTA));
        assertThat(pagina(get(LISTA).session(siguiente))).contains("Guarda los anuncios que te interesen").doesNotContain(inmueble.getTitulo());
    }

    @Test
    void unFavoritoOcultoConservaSoloElTituloOriginalYPermiteQuitarlo() throws Exception {
        var titular = cuenta("Titular del inmueble", "PROPIETARIO");
        var interesado = cuenta("Titular del favorito", "INQUILINO");
        var inmueble = propiedad(titular);
        navegador.perform(cambiar(inmueble, true).with(como(interesado))).andExpect(redirectedUrl(LISTA));
        navegador.perform(post("/inmuebles/vigencia").with(como(titular)).with(csrf()).param("operacion", "PAUSAR")
                .param("idInmueble", inmueble.getIdInmueble().toString()).param("versionInmueble", inmueble.getVersion().toString()))
                .andExpect(status().is3xxRedirection());
        var pausado = inmuebles.findById(inmueble.getIdInmueble()).orElseThrow();
        pausado.setTitulo("Título nuevo mientras está oculto");
        inmuebles.saveAndFlush(pausado);
        String lista = pagina(get(LISTA).with(como(interesado)));
        assertThat(lista).contains("Pausado", inmueble.getTitulo(), "Quitar de favoritos")
                .doesNotContain("Título nuevo mientras está oculto", "S/ 1,000.00", "Ver ficha");
        pausado = inmuebles.findById(inmueble.getIdInmueble()).orElseThrow();
        pausado.marcarAlquilado();
        inmuebles.saveAndFlush(pausado);
        assertThat(pagina(get(LISTA).with(como(interesado)))).contains("Alquilado", inmueble.getTitulo()).doesNotContain("Ver ficha");
        navegador.perform(cambiar(inmueble, false).with(como(interesado))).andExpect(redirectedUrl(LISTA));
        assertThat(consultas.queryForObject("SELECT count(*) FROM favoritos_inmueble", Integer.class)).isZero();
    }

    @Test
    void rechazaLaMutacionSinCsrfYNoPermiteGuardarUnAnuncioOculto() throws Exception {
        var inmueble = propiedad(cuenta("Propietario para prueba", "PROPIETARIO"));
        var interesado = cuenta("Solicitante de favorito", "INQUILINO");
        navegador.perform(get(LISTA)).andExpect(redirectedUrl("/?vista=login"));
        navegador.perform(post("/favoritos/cambiar").with(como(interesado)).header("Origin", "http://localhost")
                .param("idInmueble", inmueble.getIdInmueble().toString()).param("guardar", "true")).andExpect(status().isForbidden());
        navegador.perform(cambiar(inmueble, true).param("regreso", "//exterior.invalid/ruta"))
                .andExpect(redirectedUrl("/?vista=login"));
        inmueble.setSelloVerificacion("PENDIENTE DE VALIDACIÓN");
        inmuebles.saveAndFlush(inmueble);
        navegador.perform(cambiar(inmueble, true).with(como(interesado))).andExpect(status().isNotFound());
        assertThat(consultas.queryForObject("SELECT count(*) FROM favoritos_inmueble", Integer.class)).isZero();
    }

    @Test
    void descargaLaTablaDeTresFavoritosEnElOrdenSeleccionado() throws Exception {
        var titular = cuenta("Titular de la comparación", "PROPIETARIO");
        var interesado = cuenta("Inés de la selección", "INQUILINO");
        interesado.setTelefono("955000123");
        interesado = usuarios.saveAndFlush(interesado);
        var primero = guardarFavorito(titular, interesado, "Ático en la avenida", "1250.50");
        var segundo = guardarFavorito(titular, interesado, "Vivienda en la alameda", "2200.00");
        var tercero = guardarFavorito(titular, interesado, "Departamento de Moisés", "900.75");
        consultas.update("""
                UPDATE inmuebles SET tipo_vivienda = 'CUARTO', habitaciones = 1, banos = 1, area_m2 = 24,
                    bano_cuarto = 'COMPARTIDO', espacios_compartidos = 'Cocina y lavandería', mantenimiento_soles = 80,
                    adelanto_soles = 425, agua_cobro = 'INCLUIDO', luz_cobro = 'CONSUMO',
                    internet_cobro = 'FIJO', internet_importe = 45.25, gas_cobro = 'NO_APLICA'
                WHERE id_inmueble = ?
                """, segundo.getIdInmueble());
        String[] seleccion = identificadores(tercero, primero, segundo);

        assertThat(pagina(get(COMPARADOR).with(como(interesado)))).doesNotContain("Descargar PDF");
        for (int cantidad = 1; cantidad < seleccion.length; cantidad++) {
            assertThat(pagina(get(COMPARADOR).with(como(interesado)).param("comparar", Arrays.copyOf(seleccion, cantidad))))
                    .contains("Renta al mes").doesNotContain("Descargar PDF");
        }
        String vista = pagina(get(COMPARADOR).with(como(interesado)).param("comparar", seleccion));
        assertThat(vista).contains(DESCARGA + "?comparar=" + String.join("&amp;comparar=", seleccion), "Descargar PDF", "Desde S/ 1,250.50");

        try (var documento = Loader.loadPDF(descargar(interesado, seleccion))) {
            assertThat(documento.getNumberOfPages()).isEqualTo(2);
            assertThat(documento.getPage(0).getMediaBox().getWidth()).isGreaterThan(documento.getPage(0).getMediaBox().getHeight());
            String texto = textoPagina(documento, 1);
            assertThat(texto).contains(primero.getTitulo(), segundo.getTitulo(), tercero.getTitulo(),
                    "Renta al mes", "Costo mensual fijo", "Desembolso inicial", "Tipo de vivienda", "Mudanza desde",
                    "Baños", "Convivencia", "Desde S/ 1,250.50", "S/ 2,200.00", "S/ 900.75", "Por confirmar",
                    "Admite hasta 2 hijos", "Admite hasta 1 mascota · Perros y Gatos", "Normas ficticias de pruebas", "Página 1 de 2")
                    .doesNotContain(interesado.getCorreo());
            assertThat(texto.indexOf(tercero.getTitulo())).isLessThan(texto.indexOf(primero.getTitulo()));
            assertThat(texto.indexOf(primero.getTitulo())).isLessThan(texto.indexOf(segundo.getTitulo()));

            String detalle = textoPagina(documento, 2);
            assertThat(detalle).contains("Detalles de los inmuebles", primero.getTitulo(), segundo.getTitulo(), tercero.getTitulo(),
                    "Propietario o representante · " + titular.getNombreCompleto(), "Zona · Campoy", "Dirección ficticia de pruebas",
                    "Superficie · 24 m²", "Habitaciones · 1", "Baño del cuarto · Compartido", "Cocina y lavandería",
                    "Mantenimiento mensual · S/ 80.00", "Garantía · S/ 1,000.00", "Adelanto · S/ 425.00", "Agua · Incluido en la renta",
                    "Luz · Según consumo", "Internet · S/ 45.25 al mes", "Gas · No aplica", "Agua · Por confirmar",
                    "Datos de quien exportó", "Nombre · " + interesado.getNombreCompleto(), "Perfil · Inquilino",
                    "Correo · " + interesado.getCorreo(), "Teléfono · " + interesado.getTelefono(), "Página 2 de 2")
                    .doesNotContain(titular.getCorreo(), titular.getDni(), interesado.getDni(), segundo.getCodigoDocumento());
            assertThat(detalle.indexOf(tercero.getTitulo())).isLessThan(detalle.indexOf(primero.getTitulo()));
            assertThat(detalle.indexOf(primero.getTitulo())).isLessThan(detalle.indexOf(segundo.getTitulo()));
        }
    }

    @Test
    void validaLaSesionLaCantidadYLaPertenenciaDeLosFavoritosAlDescargar() throws Exception {
        var titular = cuenta("Titular de las viviendas", "PROPIETARIO");
        var interesado = cuenta("Titular de los favoritos", "INQUILINO");
        var otraCuenta = cuenta("Otro interesado", "INQUILINO");
        var primero = guardarFavorito(titular, interesado, "Primer inmueble ficticio", "1200.00");
        var segundo = guardarFavorito(titular, interesado, "Segundo inmueble ficticio", "1300.00");
        var tercero = guardarFavorito(titular, interesado, "Tercer inmueble ficticio", "1400.00");
        String[] seleccion = identificadores(primero, segundo, tercero);

        navegador.perform(get(DESCARGA).param("comparar", seleccion)).andExpect(redirectedUrl("/?vista=login"));
        navegador.perform(get(DESCARGA).with(como(interesado))).andExpect(status().isBadRequest());
        for (String[] invalida : new String[][]{{seleccion[0], seleccion[1]}, {seleccion[0], seleccion[1], ""},
                {seleccion[0], seleccion[0], seleccion[2]}, {seleccion[0], seleccion[1], seleccion[2], "1"},
                {seleccion[0], seleccion[1], "0"}, {seleccion[0], seleccion[1], "texto"}}) {
            navegador.perform(get(DESCARGA).with(como(interesado)).param("comparar", invalida)).andExpect(status().isBadRequest());
        }
        navegador.perform(get(DESCARGA).with(como(otraCuenta)).param("comparar", seleccion)).andExpect(status().isNotFound());
        navegador.perform(cambiar(tercero, false).with(como(interesado))).andExpect(redirectedUrl(LISTA));
        navegador.perform(get(DESCARGA).with(como(interesado)).param("comparar", seleccion)).andExpect(status().isNotFound());
    }

    @Test
    void paginaTextosLargosYOcultaDatosDeAnunciosQueDejaronDeEstarDisponibles() throws Exception {
        var titular = cuenta("Titular de los anuncios", "PROPIETARIO");
        var interesado = cuenta("Interesado en los anuncios", "INQUILINO");
        var oculto = guardarFavorito(titular, interesado, "Anuncio guardado original", "9100.00");
        var extenso = guardarFavorito(titular, interesado, "W".repeat(145) + " Título largo", "1900.00");
        var tercero = guardarFavorito(titular, interesado, "Vivienda junto al parque", "2000.00");
        oculto.marcarAlquilado();
        oculto.setTitulo("Título nuevo privado");
        oculto.setPropietarioNombre("Propietario del anuncio retirado");
        oculto.setDireccionReferencia("Referencia privada del anuncio retirado");
        extenso.setReglaAreasComunes("W".repeat(192) + " Última cláusula Café 🏠");
        extenso.setPropietarioNombre("W".repeat(135) + " Nombre extenso");
        extenso.setDireccionReferencia("W".repeat(175) + " Referencia final");
        inmuebles.saveAllAndFlush(Arrays.asList(oculto, extenso));
        consultas.update("""
                UPDATE inmuebles SET tipo_vivienda = 'CUARTO', habitaciones = 1, bano_cuarto = 'PRIVADO', espacios_compartidos = ?
                WHERE id_inmueble = ?
                """, "W".repeat(198) + " Espacio compartido", extenso.getIdInmueble());

        try (var documento = Loader.loadPDF(descargar(interesado, identificadores(oculto, extenso, tercero)))) {
            assertThat(documento.getNumberOfPages()).isEqualTo(3);
            assertThat(textoPagina(documento, 1)).contains("Anuncio guardado original", "No disponible", "Sin datos", "Página 1 de 3")
                    .doesNotContain("Título nuevo privado", "S/ 9,100.00");
            assertThat(textoPagina(documento, 2)).contains("Datos del anuncio", "Vivienda junto al parque", "Última cláusula Café ?");
            assertThat(textoPagina(documento, 3)).contains("Detalles de los inmuebles", "Anuncio guardado original", "No disponible",
                    "Título largo", "Nombre extenso", "Referencia final", "Espacio compartido", "Datos de quien exportó", "Página 3 de 3")
                    .doesNotContain("Título nuevo privado", "Propietario del anuncio retirado", "Referencia privada del anuncio retirado",
                            "S/ 9,100.00", "Teléfono");
            assertThat(documento.getPage(2).getMediaBox().getWidth()).isGreaterThan(documento.getPage(0).getMediaBox().getWidth());
        }
    }

    private String textoPagina(PDDocument documento, int numero) throws Exception {
        var extractor = new PDFTextStripper();
        extractor.setStartPage(numero);
        extractor.setEndPage(numero);
        return extractor.getText(documento).replaceAll("\\s+", " ");
    }

    private Inmueble guardarFavorito(Usuario titular, Usuario interesado, String titulo, String renta) throws Exception {
        var inmueble = propiedad(titular);
        inmueble.setTitulo(titulo);
        inmueble.setPrecioMensualSoles(new BigDecimal(renta));
        inmueble = inmuebles.saveAndFlush(inmueble);
        navegador.perform(cambiar(inmueble, true).with(como(interesado))).andExpect(redirectedUrl(LISTA));
        return inmueble;
    }

    private String[] identificadores(Inmueble... inmuebles) {
        return Arrays.stream(inmuebles).map(inmueble -> inmueble.getIdInmueble().toString()).toArray(String[]::new);
    }

    private byte[] descargar(Usuario interesado, String[] seleccion) throws Exception {
        return navegador.perform(get(DESCARGA).with(como(interesado)).param("comparar", seleccion))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"comparacion-inmuebles-my-home.pdf\""))
                .andReturn().getResponse().getContentAsByteArray();
    }

    private MockHttpServletRequestBuilder cambiar(Inmueble inmueble, boolean guardar) {
        return post("/favoritos/cambiar").with(csrf()).param("idInmueble", inmueble.getIdInmueble().toString())
                .param("guardar", Boolean.toString(guardar));
    }

    private MvcResult ingresar(Usuario interesado, String regreso) throws Exception {
        var envio = navegador.perform(post("/login").with(solicitud -> { solicitud.setRemoteAddr("192.0.2.57"); return solicitud; })
                .with(csrf()).param("correo", interesado.getCorreo())
                .param("password", CLAVE).param("regreso", regreso));
        return envio.andExpect(redirectedUrl(regreso)).andReturn();
    }

    private MockHttpSession sesion(MvcResult resultado) { return (MockHttpSession) resultado.getRequest().getSession(false); }

    private String pagina(MockHttpServletRequestBuilder solicitud) throws Exception {
        return navegador.perform(solicitud).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
