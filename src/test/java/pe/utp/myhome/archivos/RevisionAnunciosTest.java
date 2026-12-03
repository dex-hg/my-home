package pe.utp.myhome.archivos;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import pe.utp.myhome.PruebasBackendBase;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.moderacion.AnalizadorFotos.Categoria;
import pe.utp.myhome.moderacion.AnalizadorFotos.Resultado;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfEnvironmentVariable(named = "MYHOME_PRUEBAS_URL", matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/myhome_pruebas")
class RevisionAnunciosTest extends PruebasBackendBase {
    private static final JsonMapper JSON = JsonMapper.shared();
    private static final ConcurrentLinkedQueue<String> RESPUESTAS = new ConcurrentLinkedQueue<>();
    private static final ConcurrentLinkedQueue<JsonNode> PETICIONES = new ConcurrentLinkedQueue<>();
    private static HttpServer captura;
    @Autowired ServicioInmuebles servicio;
    @Autowired ServicioModeracionFotos moderacion;
    @Autowired ProcesadorModeracionFotos procesadorFotos;
    @Autowired ProcesadorCotejoSustento procesadorCotejo;
    @Autowired ServicioCotejoSustento cotejo;
    @Autowired AnalizadorPartidaRegistral analizadorPartida;

    @DynamicPropertySource
    static void configurarCaptura(DynamicPropertyRegistry propiedades) throws IOException {
        captura = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        captura.createContext("/v1beta/interactions", RevisionAnunciosTest::responderGemini);
        captura.createContext("/api/", intercambio -> responder(intercambio, 200, """
                {"features":[{"geometry":{"type":"Point","coordinates":[-76.969,-12.0165]},
                "properties":{"street":"Calle Ficticia","housenumber":"123","district":"San Juan de Lurigancho"}}]}
                """));
        captura.start();
        String destino = "http://127.0.0.1:" + captura.getAddress().getPort();
        propiedades.add("myhome.gemini.captura-url", () -> destino);
        propiedades.add("myhome.gemini.modo", () -> "automatico");
        propiedades.add("myhome.mapas.geocodificador-url", () -> destino);
    }

    @BeforeEach
    void reiniciarCaptura() { RESPUESTAS.clear(); PETICIONES.clear(); }

    @AfterAll
    static void cerrarCaptura() { if (captura != null) { captura.stop(0); } }

    @Test
    void elProcesoPdfRecibeSoloElEntornoMinimoDelSistema() {
        var proceso = ValidadorSustento.procesoPdf(Path.of("documento.pdf"), ValidadorSustento.class);
        assertThat(proceso.environment().keySet()).isSubsetOf("SystemRoot");
    }

    @Test
    void elLoteMixtoConservaLaPortadaAdmitidaYRetiraSoloElArchivoRechazado() throws Exception {
        var propietario = cuenta("Titular de fotos ficticias", "PROPIETARIO");
        var revisor = cuenta("Revisor de fotos ficticias", "ADMIN");
        var inmueble = propiedad(propietario);
        var original = foto("portada-original.jpg", Color.BLUE);
        Long portada = consultas.queryForObject("""
                INSERT INTO fotos_inmueble(id_inmueble,nombre,contenido,miniatura) VALUES (?,?,?,?) RETURNING id_foto
                """, Long.class, inmueble.getIdInmueble(), original.nombre(), original.contenido(), original.miniatura());
        inmueble.setIdFotoPortada(portada);
        inmueble = inmuebles.saveAndFlush(inmueble);
        actuarComo(propietario);
        var nuevas = List.of(foto("portada-rechazada.jpg", Color.RED), foto("patio-admitido.jpg", Color.GREEN),
                foto("foto-dudosa.jpg", Color.ORANGE), foto("foto-con-fallo.jpg", Color.PINK));
        servicio.actualizarArchivos(inmueble.getIdInmueble(), inmueble.getVersion(),
                new ArchivosPreparados(null, nuevas, List.of(portada), "nueva-0"));
        Long rechazada = idFoto("portada-rechazada.jpg");
        Long admitida = idFoto("patio-admitido.jpg");
        navegador.perform(get(ruta(inmueble, portada))).andExpect(status().isOk());
        navegador.perform(get(ruta(inmueble, admitida))).andExpect(status().isNotFound());
        RESPUESTAS.add(resultado("IRRELEVANTE", true, "La imagen no muestra una vivienda."));
        RESPUESTAS.add(resultado("PERMITIDA", true, "Se distingue un patio de vivienda."));
        RESPUESTAS.add(resultado("DUDOSA", false, "No se distingue el espacio."));
        procesadorFotos.procesar();
        assertThat(PETICIONES).hasSize(4).allSatisfy(peticion -> {
            assertThat(peticion.path("store").booleanValue()).isFalse();
            assertThat(peticion.path("input").get(1).path("mime_type").stringValue()).isEqualTo("image/jpeg");
        });
        assertThat(actual(inmueble).getIdFotoPortada()).isEqualTo(portada);
        assertThat(ServicioInmuebles.aprobado(actual(inmueble))).isTrue();
        assertThat(consultas.queryForList("SELECT nombre FROM fotos_inmueble WHERE publicada", String.class))
                .containsExactlyInAnyOrder("portada-original.jpg", "patio-admitido.jpg");
        assertThat(consultas.queryForObject("SELECT count(*) FROM fotos_inmueble WHERE id_foto=?", Integer.class, rechazada)).isZero();
        assertThat(consultas.queryForList("SELECT nombre FROM revisiones_foto WHERE estado='MESA'", String.class))
                .containsExactlyInAnyOrder("foto-dudosa.jpg", "foto-con-fallo.jpg");
        navegador.perform(get(ruta(inmueble, admitida))).andExpect(status().isOk());
        navegador.perform(get(ruta(inmueble, rechazada)).with(como(revisor))).andExpect(status().isNotFound());
        navegador.perform(get("/?vista=archivos&inmueble=" + inmueble.getIdInmueble()).with(como(propietario)))
                .andExpect(content().string(containsString("La imagen no muestra una vivienda.")));
        navegador.perform(get("/?vista=admin").with(como(revisor)))
                .andExpect(content().string(containsString("Fotos por revisar")));
    }

    @Test
    void unaRespuestaTardiaNoModificaElLoteNuevo() throws Exception {
        var propietario = cuenta("Titular con cambios", "PROPIETARIO");
        var inmueble = propiedad(propietario);
        actuarComo(propietario);
        guardarFoto(inmueble, "edicion-anterior.jpg");
        var anterior = moderacion.tomar();
        guardarFoto(actual(inmueble), "edicion-actual.jpg");
        moderacion.finalizar(anterior, new Resultado(Categoria.PERMITIDA, true, "Una fotografía admitida.", "prueba"));
        assertThat(consultas.queryForObject("SELECT estado FROM revisiones_foto WHERE id_revision=?", String.class,
                anterior.revision())).isEqualTo("SUPERADA");
        assertThat(consultas.queryForList("SELECT nombre FROM fotos_inmueble", String.class)).containsExactly("edicion-actual.jpg");
        assertThat(actual(inmueble).getIdFotoPortada()).isNull();
    }

    @Test
    void cotejaLosCamposPorPaginaConFragmentosMinimosYDejaLegibleElOriginal() throws Exception {
        var propietario = cuenta("Titular de Prueba", "PROPIETARIO");
        var revisor = cuenta("Revisor del expediente", "ADMIN");
        var inmueble = propiedad(propietario);
        inmueble.setCodigoDocumento("12345678");
        inmueble.setDireccionReferencia("Calle Ficticia 123");
        inmueble = inmuebles.saveAndFlush(inmueble);
        byte[] original = pdfConCampos(List.of("Partida registral: 12345678", "Titular: TITULAR DE PRUEBA DNI 99001122",
                "Direccion del predio: Calle Ficticia 123", "Area del inmueble: 120 m2", "Correo privado: no-enviar@example.invalid"));
        actuarComo(propietario);
        servicio.actualizarArchivos(inmueble.getIdInmueble(), inmueble.getVersion(),
                new ArchivosPreparados(new ArchivosPreparados.Sustento("partida-ficticia.pdf", original), List.of(), List.of(), ""));
        RESPUESTAS.add("{\"indices\":[0,1,2]}");
        procesadorCotejo.procesar();
        JsonNode peticion = PETICIONES.remove();
        assertThat(peticion.path("input")).hasSize(1);
        assertThat(peticion.path("input").get(0).path("text").stringValue()).contains("12345678", "Calle Ficticia 123")
                .doesNotContain("TITULAR DE PRUEBA", "99001122", "no-enviar", "%PDF");
        actuarComo(revisor);
        var resultado = cotejo.consultar(actual(inmueble)).resultado();
        assertThat(resultado.campos()).extracting(AnalizadorPartidaRegistral.Comparacion::estadoVisible)
                .containsExactly("Coincide", "Coincide", "Coincide", "Discrepa", "Coincide");
        assertThat(resultado.campos().getFirst().pagina()).isEqualTo(2);
        navegador.perform(get("/?vista=archivos&inmueble=" + inmueble.getIdInmueble()).with(como(revisor)))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Página 2")))
                .andExpect(content().string(containsString("Abrir verificador de SUNARP")));
        var actual = actual(inmueble);
        navegador.perform(get("/inmuebles/" + inmueble.getIdInmueble() + "/sustentos/" + actual.getIdSustentoActual())
                        .with(como(propietario))).andExpect(content().bytes(original));
    }

    @Test
    void cotejaLaDescripcionYElUltimoTitularExplicitoDeUnaPartidaNarrativa() throws IOException {
        String direccion = "Sub Lote Z, ubicado a la altura del Km 6 de la carretera Ficticia.";
        byte[] partida = pdfConCampos(List.of("Partida N.° 10987654",
                "RUBRO: ANTECEDENTE DOMINIAL", "A00001 - P.E. N.° 00020249", "Área: 60 m²",
                "RUBRO: DESCRIPCIÓN DEL INMUEBLE", "B00001 — " + direccion,
                "Linderos: frente, 20 ml. Área: 1,250.00 m². Perímetro: 80 ml.",
                "Superficie del predio: 1.250,00 m²",
                "RUBRO: TÍTULOS DE DOMINIO", "C00001. Compró el predio TITULAR ANTERIOR.",
                "C00002. Último titular de dominio que aparece en los",
                "asientos de la partida adjunta: TITULAR VIGENTE S.A. DNI 99001122",
                "RUBRO: CARGAS Y GRAVÁMENES", "Área: 20 m²"));
        RESPUESTAS.add("{\"indices\":[0,1,2]}");

        var resultado = analizadorPartida.cotejar(new AnalizadorPartidaRegistral.Datos("10987654",
                "Titular Vigente S.A.", direccion, 1250, null, null, true, partida));

        assertThat(resultado.campos().subList(0, 4)).allSatisfy(campo -> {
            assertThat(campo.estado()).isEqualTo(AnalizadorPartidaRegistral.Estado.COINCIDE);
            assertThat(campo.pagina()).isEqualTo(2);
        });
        assertThat(resultado.campos().get(1).valor()).isEqualTo("TITULAR VIGENTE S.A.");
        var fragmentos = JSON.readTree(PETICIONES.remove().path("input").get(0).path("text").stringValue());
        assertThat(fragmentos).hasSize(3);
        assertThat(fragmentos.toString()).contains("10987654", direccion)
                .doesNotContain("20249", "TITULAR", "99001122", "Linderos", "Perímetro");
    }

    @Test
    void unSustentoSustituidoNoPublicaElCotejoTardioYUnPdfSinTextoQuedaInconcluso() throws Exception {
        var propietario = cuenta("Titular ficticia", "PROPIETARIO");
        var revisor = cuenta("Administrador ficticio", "ADMIN");
        var inmueble = propiedad(propietario);
        actuarComo(propietario);
        guardarSustento(inmueble, pdfConCampos(List.of("Partida registral: 12345678")));
        var anterior = cotejo.tomar();
        guardarSustento(actual(inmueble), pdfConCampos(List.of()));
        cotejo.finalizar(anterior, new AnalizadorPartidaRegistral.Resultado("Resultado de otra edición", List.of()));
        procesadorCotejo.procesar();
        assertThat(PETICIONES).isEmpty();
        assertThat(consultas.queryForObject("SELECT estado FROM cotejos_sustento WHERE id_cotejo=?", String.class,
                anterior.id())).isEqualTo("SUPERADO");
        actuarComo(revisor);
        var vigente = cotejo.consultar(actual(inmueble));
        assertThat(vigente.edicion()).isEqualTo(2);
        assertThat(vigente.resultado().campos()).extracting(AnalizadorPartidaRegistral.Comparacion::estadoVisible).containsOnly("Inconcluso");
    }

    private static void responderGemini(HttpExchange intercambio) throws IOException {
        PETICIONES.add(JSON.readTree(intercambio.getRequestBody()));
        String respuesta = RESPUESTAS.poll();
        if (respuesta == null || intercambio.getRequestHeaders().containsKey("x-goog-api-key")) {
            responder(intercambio, 503, "{}");
            return;
        }
        responder(intercambio, 200, JSON.writeValueAsString(Map.of("status", "completed", "steps",
                List.of(Map.of("type", "model_output", "content", List.of(Map.of("type", "text", "text", respuesta)))))));
    }

    private static void responder(HttpExchange intercambio, int estado, String cuerpo) throws IOException {
        try (intercambio) {
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().set("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, bytes.length);
            intercambio.getResponseBody().write(bytes);
        }
    }

    private String resultado(String categoria, boolean concluyente, String motivo) {
        return JSON.writeValueAsString(Map.of("categoria", categoria, "concluyente", concluyente, "motivo", motivo));
    }

    private Long idFoto(String nombre) {
        return consultas.queryForObject("SELECT id_foto FROM fotos_inmueble WHERE nombre=?", Long.class, nombre);
    }

    private Inmueble actual(Inmueble inmueble) { return inmuebles.findById(inmueble.getIdInmueble()).orElseThrow(); }
    private String ruta(Inmueble inmueble, Long foto) { return "/inmuebles/" + inmueble.getIdInmueble() + "/fotos/" + foto; }
    private void guardarFoto(Inmueble inmueble, String nombre) throws Exception {
        servicio.actualizarArchivos(inmueble.getIdInmueble(), inmueble.getVersion(),
                new ArchivosPreparados(null, List.of(foto(nombre, Color.BLUE)), List.of(), "nueva-0"));
    }

    private void guardarSustento(Inmueble inmueble, byte[] contenido) {
        servicio.actualizarArchivos(inmueble.getIdInmueble(), inmueble.getVersion(),
                new ArchivosPreparados(new ArchivosPreparados.Sustento("sustento-ficticio.pdf", contenido), List.of(), List.of(), ""));
    }

    private ArchivosPreparados.Foto foto(String nombre, Color color) throws IOException {
        var imagen = new BufferedImage(320, 240, BufferedImage.TYPE_INT_RGB);
        var dibujo = imagen.createGraphics();
        dibujo.setColor(color);
        dibujo.fillRect(0, 0, 320, 240);
        dibujo.dispose();
        var salida = new ByteArrayOutputStream();
        ImageIO.write(imagen, "jpeg", salida);
        return new ArchivosPreparados.Foto(nombre, salida.toByteArray(), salida.toByteArray());
    }

    private byte[] pdfConCampos(List<String> campos) throws IOException {
        try (var documento = new PDDocument(); var salida = new ByteArrayOutputStream()) {
            documento.addPage(new PDPage());
            var pagina = new PDPage();
            documento.addPage(pagina);
            try (var texto = new PDPageContentStream(documento, pagina)) {
                texto.beginText();
                texto.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                texto.setLeading(18);
                texto.newLineAtOffset(40, 700);
                for (String campo : campos) {
                    texto.showText(campo);
                    texto.newLine();
                }
                texto.endText();
            }
            documento.save(salida);
            return salida.toByteArray();
        }
    }
}
