package pe.utp.myhome;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ArchivosAnunciosTest extends PruebasBackendBase {
    @Test
    void publicaSustentoPrivadoYLaPortadaElegidaSoloTrasAprobar() throws Exception {
        var propietario = cuenta("Titular ficticio", "PROPIETARIO");
        var otro = cuenta("Otra cuenta propietaria", "PROPIETARIO");
        var administrador = cuenta("Revisor ficticio", "ADMIN");
        var sustento = pdf("partida-ficticia.pdf", 1);
        navegador.perform(multipart("/publicar").file(sustento)
                        .file(foto("sala.png", 800, 600, Color.BLUE))
                        .file(foto("patio.png", 2000, 1000, Color.GREEN))
                        .param("portadaFoto", "nueva-1").params(datosPublicacion()).with(como(propietario))
                        .with(csrf().asHeader()))
                .andExpect(redirectedUrl("/?vista=publicar"));
        var inmueble = inmuebles.findAll().getFirst();
        Long patio = consultas.queryForObject("SELECT id_foto FROM fotos_inmueble WHERE nombre='patio.png'", Long.class);
        String foto = rutaFoto(inmueble, patio);
        String documento = rutaSustento(inmueble, inmueble.getIdSustentoActual());
        assertThat(inmueble.getIdFotoPortada()).isNull();
        navegador.perform(get(foto)).andExpect(status().isNotFound());
        navegador.perform(get(foto).with(como(otro))).andExpect(status().isNotFound());
        navegador.perform(get(documento)).andExpect(redirectedUrl("/?vista=login"));
        navegador.perform(get(documento).with(como(otro))).andExpect(status().isNotFound());
        navegador.perform(get(documento).with(como(administrador)))
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().bytes(sustento.getBytes()));
        navegador.perform(get("/").param("vista", "admin").with(como(administrador)))
                .andExpect(content().string(containsString("partida-ficticia.pdf")))
                .andExpect(content().string(containsString("Pendiente de revisión")));
        navegador.perform(get("/").param("vista", "archivos").param("inmueble", inmueble.getIdInmueble().toString())
                        .with(como(administrador)))
                .andExpect(content().string(containsString(foto)));
        aprobar(inmueble, administrador);
        navegador.perform(get(foto)).andExpect(status().isNotFound());
        admitirFotos(inmueble, administrador);
        assertThat(actual(inmueble).getIdFotoPortada()).isEqualTo(patio);

        byte[] grande = navegador.perform(get(foto)).andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andReturn().getResponse().getContentAsByteArray();
        byte[] miniatura = navegador.perform(get(foto).param("miniatura", "true")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(ImageIO.read(new ByteArrayInputStream(grande)).getWidth()).isEqualTo(1600);
        assertThat(ImageIO.read(new ByteArrayInputStream(miniatura)).getWidth()).isEqualTo(640);
        navegador.perform(get("/").param("vista", "buscar").param("inmueble", inmueble.getIdInmueble().toString()))
                .andExpect(content().string(containsString("Ver foto 2 de 2")))
                .andExpect(content().string(not(containsString(documento))))
                .andExpect(content().string(not(containsString("partida-ficticia.pdf"))));
        navegador.perform(get("/").param("vista", "buscar"))
                .andExpect(content().string(containsString(foto + "?miniatura=true")));
    }

    @Test
    void reemplazarSustentoConservaLaVersionDeLaDecisionAnterior() throws Exception {
        var propietario = cuenta("Titular ficticio", "PROPIETARIO");
        var administrador = cuenta("Revisor ficticio", "ADMIN");
        var original = pdf("primera-version.pdf", 1);
        navegador.perform(multipart("/publicar").file(original).params(datosPublicacion())
                        .with(como(propietario)).with(csrf().asHeader()))
                .andExpect(status().is3xxRedirection());
        var inmueble = inmuebles.findAll().getFirst();
        String identificador = inmueble.getIdInmueble().toString();
        navegador.perform(post("/admin/rechazar").with(como(administrador)).with(csrf().asHeader())
                        .param("idInmueble", identificador).param("versionInmueble", inmueble.getVersion().toString())
                        .param("motivo", "Adjunta una copia legible del documento."))
                .andExpect(status().is3xxRedirection());
        var rechazado = actual(inmueble);
        navegador.perform(get("/").param("vista", "publicar").param("editar", identificador).with(como(propietario)))
                .andExpect(content().string(containsString("primera-version.pdf")));
        navegador.perform(multipart("/inmuebles/reenviar").file(pdf("segunda-version.pdf", 2)).params(datosPublicacion())
                        .param("idInmueble", identificador).param("versionInmueble", rechazado.getVersion().toString())
                        .with(como(propietario)).with(csrf().asHeader()))
                .andExpect(redirectedUrl("/?vista=publicar"));
        var corregido = actual(inmueble);
        assertThat(corregido.getIdSustentoActual()).isNotEqualTo(inmueble.getIdSustentoActual());
        navegador.perform(post("/admin/aprobar").with(como(administrador)).with(csrf().asHeader())
                        .param("idInmueble", identificador).param("versionInmueble", rechazado.getVersion().toString()))
                .andExpect(status().isConflict());
        aprobar(corregido, administrador);
        var historial = movimientos.listarDeInmueble(inmueble.getIdInmueble());
        assertThat(historial.stream().filter(evento -> "RECHAZADO".equals(evento.getAccion())).findFirst().orElseThrow()
                .getIdSustento()).isEqualTo(inmueble.getIdSustentoActual());
        assertThat(historial.getFirst().getIdSustento()).isEqualTo(corregido.getIdSustentoActual());
        navegador.perform(get(rutaSustento(inmueble, inmueble.getIdSustentoActual())).with(como(propietario)))
                .andExpect(content().bytes(original.getBytes()));
        navegador.perform(get("/").param("vista", "historial-anuncio").param("inmueble", identificador).with(como(propietario)))
                .andExpect(content().string(containsString("Versión 1 · primera-version.pdf")))
                .andExpect(content().string(containsString("Versión 2 · segunda-version.pdf")));
    }

    @Test
    void archivosInvalidosConservanElFormularioYSoloSeGuardanCargasCompletas() throws Exception {
        var propietario = cuenta("Titular ficticio", "PROPIETARIO");
        var falso = new MockMultipartFile("sustento", "partida.pdf", "application/pdf", new byte[]{1, 2, 3});
        var respuesta = navegador.perform(multipart("/publicar").file(falso).file(foto("sala.png", 320, 240, Color.BLUE))
                        .params(datosPublicacion()).with(como(propietario)).with(csrf().asHeader())
                        .accept(MediaType.TEXT_HTML))
                .andExpect(redirectedUrl("/?vista=publicar&nuevo=true"))
                .andExpect(flash().attributeExists("publicacionPrevia"))
                .andExpect(flash().attribute("mensajeError", containsString("PDF válido"))).andReturn();
        String formulario = navegador.perform(get("/?vista=publicar&nuevo=true").with(como(propietario))
                        .flashAttrs(respuesta.getFlashMap()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(formulario).contains("Número o código de acreditación", "Titular ficticio",
                        "value=\"" + datosPublicacion().getFirst("titulo") + "\"", "PDF válido")
                .doesNotContain("name=\"dni\"", propietario.getDni(), "id=\"titulo-mis-inmuebles\"");
        navegador.perform(get("/?vista=publicar").with(como(propietario)))
                .andExpect(content().string(not(containsString("id=\"publicacionInmueble\""))));
        navegador.perform(multipart("/publicar").file(foto("miniatura.png", 80, 60, Color.BLUE))
                        .params(datosPublicacion()).with(como(propietario)).with(csrf().asHeader()))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("miniatura.png")));
        navegador.perform(multipart("/publicar").file(pdf("exceso-de-paginas.pdf", 13))
                        .params(datosPublicacion()).with(como(propietario)).with(csrf().asHeader()))
                .andExpect(status().isBadRequest());
        assertThat(inmuebles.count()).isZero();
        assertThat(consultas.queryForObject("SELECT count(*) FROM fotos_inmueble", Integer.class)).isZero();
        assertThat(consultas.queryForObject("SELECT count(*) FROM sustentos_inmueble", Integer.class)).isZero();
    }

    @Test
    void retiraPortadaDeUnAnuncioExistenteYRevisaLaGaleriaRestante() throws Exception {
        var propietario = cuenta("Titular ficticio", "PROPIETARIO");
        var administrador = cuenta("Revisor ficticio", "ADMIN");
        var inmueble = propiedad(propietario);
        navegador.perform(multipart("/inmuebles/archivos").file(foto("sala.png", 320, 240, Color.BLUE))
                        .file(foto("patio.png", 320, 240, Color.GREEN)).with(como(propietario)).with(csrf().asHeader())
                        .param("idInmueble", inmueble.getIdInmueble().toString())
                        .param("versionInmueble", inmueble.getVersion().toString()))
                .andExpect(status().is3xxRedirection());
        admitirFotos(inmueble, administrador);
        var aprobado = actual(inmueble);
        String identificador = inmueble.getIdInmueble().toString();
        navegador.perform(get("/").param("vista", "archivos").param("inmueble", identificador).with(como(propietario)))
                .andExpect(content().string(containsString("Retirar sala.png")));
        navegador.perform(multipart("/inmuebles/archivos").with(como(propietario)).with(csrf().asHeader())
                        .param("idInmueble", identificador).param("versionInmueble", aprobado.getVersion().toString())
                        .param("retirarFoto", aprobado.getIdFotoPortada().toString()))
                .andExpect(status().is3xxRedirection());
        var actualizado = actual(inmueble);
        assertThat(actualizado.getIdFotoPortada()).isNotEqualTo(aprobado.getIdFotoPortada());
        assertThat(actualizado.getVersion()).isGreaterThan(aprobado.getVersion());
        navegador.perform(get(rutaFoto(aprobado, aprobado.getIdFotoPortada())).with(como(propietario)))
                .andExpect(status().isNotFound());
        navegador.perform(get(rutaFoto(actualizado, actualizado.getIdFotoPortada()))).andExpect(status().isOk());
        navegador.perform(get("/").param("vista", "buscar"))
                .andExpect(content().string(containsString(rutaFoto(actualizado, actualizado.getIdFotoPortada()))))
                .andExpect(content().string(not(containsString("images.unsplash.com"))));
    }

    @Test
    void admiteDiezFotosYSustituyeTodasLasGuardadasEnUnLote() throws Exception {
        var propietario = cuenta("Titular de la galería", "PROPIETARIO");
        var administrador = cuenta("Revisor de la galería", "ADMIN");
        var formulario = multipart("/publicar").file(pdf("sustento.pdf", 1)).params(datosPublicacion())
                .param("portadaFoto", "nueva-9").with(como(propietario)).with(csrf().asHeader());
        for (int numero = 1; numero <= 10; numero++) {
            formulario.file(foto("foto-" + numero + ".png", 320, 240, Color.BLUE));
        }
        navegador.perform(formulario).andExpect(redirectedUrl("/?vista=publicar"));
        var inmueble = inmuebles.findAll().getFirst();
        aprobar(inmueble, administrador);
        admitirFotos(inmueble, administrador);
        var guardado = actual(inmueble);
        Long portada = consultas.queryForObject("SELECT id_foto FROM fotos_inmueble WHERE nombre='foto-10.png'", Long.class);
        assertThat(guardado.getIdFotoPortada()).isEqualTo(portada);
        var existentes = consultas.queryForList("SELECT id_foto FROM fotos_inmueble", String.class);
        assertThat(existentes).hasSize(10);

        String identificador = guardado.getIdInmueble().toString();
        String version = guardado.getVersion().toString();
        var cambiar = multipart("/inmuebles/archivos").file(foto("reemplazo.png", 320, 240, Color.GREEN))
                .param("idInmueble", identificador).param("versionInmueble", version)
                .with(como(propietario)).with(csrf().asHeader());
        navegador.perform(cambiar).andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("admite hasta 10 fotografías")));
        navegador.perform(cambiar.param("retirarFoto", existentes.toArray(String[]::new)))
                .andExpect(redirectedUrl("/?vista=archivos&inmueble=" + identificador));
        admitirFotos(inmueble, administrador);
        assertThat(consultas.queryForList("SELECT nombre FROM fotos_inmueble", String.class))
                .containsExactly("reemplazo.png");
    }

    @Test
    void rechazaOnceFotosEnLaMismaCarga() throws Exception {
        var propietario = cuenta("Titular de la galería", "PROPIETARIO");
        var formulario = multipart("/publicar").params(datosPublicacion()).with(como(propietario)).with(csrf().asHeader());
        for (int numero = 1; numero <= 11; numero++) {
            formulario.file(foto("foto-" + numero + ".png", 320, 240, Color.BLUE));
        }
        navegador.perform(formulario).andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("un PDF y 10 fotografías")));
        assertThat(inmuebles.count()).isZero();
    }

    @Test
    void multipartExigePermisoYBloqueaCamposOArchivosInesperados() throws Exception {
        var propietario = cuenta("Titular ficticio", "PROPIETARIO");
        var visitante = cuenta("Visitante ficticio", "INQUILINO");
        var datos = datosPublicacion();
        navegador.perform(multipart("/publicar").params(datos).with(como(propietario)).with(csrf()))
                .andExpect(status().isForbidden());
        navegador.perform(multipart("/publicar").params(datos).with(como(visitante)).with(csrf().asHeader()))
                .andExpect(status().isForbidden());
        var inesperado = new MockMultipartFile("idPropietario", "otro.txt", "text/plain", "1".getBytes(StandardCharsets.UTF_8));
        navegador.perform(multipart("/publicar").file(inesperado).params(datos).with(como(propietario)).with(csrf().asHeader()))
                .andExpect(status().isBadRequest());
        assertThat(inmuebles.count()).isZero();
    }

    private Inmueble actual(Inmueble inmueble) { return inmuebles.findById(inmueble.getIdInmueble()).orElseThrow(); }

    private void admitirFotos(Inmueble inmueble, Usuario administrador) throws Exception {
        var revisiones = consultas.queryForList("""
                SELECT r.id_revision FROM revisiones_foto r JOIN lotes_fotos l USING(id_lote)
                WHERE l.id_inmueble=? AND l.estado='ACTIVO' ORDER BY r.id_revision
                """, Long.class, inmueble.getIdInmueble());
        for (Long revision : revisiones) {
            navegador.perform(post("/admin/fotos/decidir").with(como(administrador)).with(csrf().asHeader())
                            .param("idInmueble", inmueble.getIdInmueble().toString())
                            .param("idRevision", revision.toString()).param("accion", "ADMITIR"))
                    .andExpect(status().is3xxRedirection());
        }
    }

    private void aprobar(Inmueble inmueble, Usuario administrador) throws Exception {
        navegador.perform(post("/admin/aprobar").with(como(administrador)).with(csrf().asHeader())
                        .param("idInmueble", inmueble.getIdInmueble().toString()).param("versionInmueble", inmueble.getVersion().toString()))
                .andExpect(redirectedUrl("/?vista=admin"));
    }

    private String rutaFoto(Inmueble inmueble, Long foto) {
        return "/inmuebles/" + inmueble.getIdInmueble() + "/fotos/" + foto;
    }

    private String rutaSustento(Inmueble inmueble, Long documento) {
        return "/inmuebles/" + inmueble.getIdInmueble() + "/sustentos/" + documento;
    }

    private MockMultipartFile pdf(String nombre, int paginas) throws IOException {
        var salida = new ByteArrayOutputStream();
        try (var documento = new PDDocument()) {
            for (int pagina = 0; pagina < paginas; pagina++) { documento.addPage(new PDPage()); }
            documento.save(salida);
        }
        return new MockMultipartFile("sustento", nombre, "application/pdf", salida.toByteArray());
    }

    private MockMultipartFile foto(String nombre, int ancho, int alto, Color color) throws IOException {
        var imagen = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
        var dibujo = imagen.createGraphics();
        try {
            dibujo.setColor(color);
            dibujo.fillRect(0, 0, ancho, alto);
        } finally {
            dibujo.dispose();
        }
        var salida = new ByteArrayOutputStream();
        ImageIO.write(imagen, "png", salida);
        return new MockMultipartFile("fotos", nombre, "image/png", salida.toByteArray());
    }
}
