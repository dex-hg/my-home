package pe.utp.myhome.favoritos;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import static pe.utp.myhome.favoritos.LienzoComparacionPdf.*;

final class GeneradorComparacionPdf {
    private static final String TITULO = "Comparación de inmuebles";
    private static final String FUENTE = "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf";
    private static final float ANCHO_PAGINA = PDRectangle.A4.getHeight();
    private static final float ALTO_PAGINA = PDRectangle.A4.getWidth();
    private static final float INICIO_TABLA = ALTO_PAGINA - DISTANCIA_INICIO;
    private static final float ANCHO_ETIQUETA = 135;
    private static final float ANCHO_ANUNCIO = (ANCHO_PAGINA - 2 * MARGEN - ANCHO_ETIQUETA)
            / ServicioFavoritos.MAXIMO_ANUNCIOS;
    private static final float RELLENO = 8;
    private static final float CUERPO = 11;
    private static final float INTERLINEADO = 15;

    private GeneradorComparacionPdf() { }

    static byte[] generar(TablaComparacionFavoritos tabla, PaginaDetallesComparacionPdf.Exportador exportador) throws IOException {
        // PDFBox incluye esta fuente con su licencia. Incrustarla evita depender del sistema operativo.
        try (var documento = new PDDocument(); var datosFuente = PDType0Font.class.getResourceAsStream(FUENTE)) {
            if (datosFuente == null) { throw new IOException("No se encontró la fuente del comparador."); }
            var fuente = PDType0Font.load(documento, datosFuente);
            documento.getDocumentInformation().setTitle(TITULO + " | My Home");
            documento.getDocumentCatalog().setLanguage("es-PE");

            var cabecera = prepararCabecera(tabla, fuente);
            var paginas = paginar(cabecera, prepararFilas(tabla, fuente));
            int total = paginas.size() + 1;
            for (int numero = 0; numero < paginas.size(); numero++) {
                dibujarPagina(documento, fuente, cabecera, paginas.get(numero), numero + 1, total);
            }
            PaginaDetallesComparacionPdf.dibujar(documento, fuente, tabla.anuncios(), exportador, total);

            var salida = new ByteArrayOutputStream();
            documento.save(salida);
            return salida.toByteArray();
        }
    }

    private static FilaPdf prepararCabecera(TablaComparacionFavoritos tabla, PDType0Font fuente) throws IOException {
        var celdas = new ArrayList<List<String>>();
        celdas.add(List.of("Datos del anuncio"));
        for (var anuncio : tabla.anuncios()) {
            var lineas = ajustarCelda(anuncio.titulo(), fuente);
            if (anuncio.anuncio() == null) { lineas.addAll(ajustarCelda(anuncio.estado(), fuente)); }
            celdas.add(lineas);
        }
        return new FilaPdf(celdas);
    }

    private static List<FilaPdf> prepararFilas(TablaComparacionFavoritos tabla, PDType0Font fuente) throws IOException {
        var filas = new ArrayList<FilaPdf>();
        for (var fila : tabla.filas()) {
            var celdas = new ArrayList<List<String>>();
            celdas.add(List.of(fila.etiqueta()));
            for (var celda : fila.celdas()) {
                var lineas = new ArrayList<String>();
                for (String valor : celda.valores()) { lineas.addAll(ajustarCelda(valor, fuente)); }
                if (celda.aclaracion() != null) { lineas.addAll(ajustarCelda(celda.aclaracion(), fuente)); }
                celdas.add(lineas);
            }
            filas.add(new FilaPdf(celdas));
        }
        return filas;
    }

    private static List<String> ajustarCelda(String valor, PDType0Font fuente) throws IOException {
        return ajustar(valor, fuente, ANCHO_ANUNCIO - 2 * RELLENO, CUERPO);
    }

    private static List<List<FilaPdf>> paginar(FilaPdf cabecera, List<FilaPdf> filas) throws IOException {
        float espacioPagina = INICIO_TABLA - MARGEN - cabecera.altura();
        if (espacioPagina < INTERLINEADO + 2 * RELLENO) { throw new IOException("El encabezado supera el alto de la página."); }
        var paginas = new ArrayList<List<FilaPdf>>();
        var pagina = new ArrayList<FilaPdf>();
        float disponible = espacioPagina;
        for (var fila : filas) {
            for (int desde = 0; desde < fila.cantidadLineas();) {
                if (!pagina.isEmpty() && fila.altura() > disponible) {
                    paginas.add(pagina);
                    pagina = new ArrayList<>();
                    disponible = espacioPagina;
                }
                int caben = (int) ((disponible - 2 * RELLENO) / INTERLINEADO);
                int hasta = Math.min(desde + caben, fila.cantidadLineas());
                var tramo = desde == 0 && hasta == fila.cantidadLineas() ? fila : fila.recortar(desde, hasta);
                pagina.add(tramo);
                disponible -= tramo.altura();
                desde = hasta;
            }
        }
        paginas.add(pagina);
        return paginas;
    }

    private static void dibujarPagina(PDDocument documento, PDType0Font fuente, FilaPdf cabecera,
                                      List<FilaPdf> filas, int numero, int total) throws IOException {
        var hoja = new PDRectangle(ANCHO_PAGINA, ALTO_PAGINA);
        var pagina = new PDPage(hoja);
        documento.addPage(pagina);
        try (var lienzo = new PDPageContentStream(documento, pagina)) {
            encabezar(lienzo, fuente, hoja, TITULO);
            float posicion = dibujarFila(lienzo, fuente, cabecera, INICIO_TABLA, true);
            for (var fila : filas) { posicion = dibujarFila(lienzo, fuente, fila, posicion, false); }
            numerar(lienzo, fuente, hoja, numero, total);
        }
    }

    private static float dibujarFila(PDPageContentStream lienzo, PDType0Font fuente, FilaPdf fila,
                                    float superior, boolean cabecera) throws IOException {
        float altura = fila.altura();
        float inferior = superior - altura;
        float izquierda = MARGEN;
        for (int columna = 0; columna < fila.celdas().size(); columna++) {
            float ancho = columna == 0 ? ANCHO_ETIQUETA : ANCHO_ANUNCIO;
            recuadro(lienzo, izquierda, superior, ancho, altura, cabecera ? ENCABEZADO : (columna == 0 ? ETIQUETA : Color.WHITE));
            escribir(lienzo, fuente, fila.celdas().get(columna), izquierda + RELLENO,
                    superior - RELLENO - CUERPO, CUERPO, INTERLINEADO, cabecera || columna == 0 ? VERDE : TINTA);
            izquierda += ancho;
        }
        return inferior;
    }

    private record FilaPdf(List<List<String>> celdas) {
        int cantidadLineas() { return celdas.stream().mapToInt(List::size).max().orElse(1); }

        float altura() { return cantidadLineas() * INTERLINEADO + 2 * RELLENO; }

        FilaPdf recortar(int desde, int hasta) {
            var tramo = new ArrayList<List<String>>();
            tramo.add(celdas.getFirst());
            for (var celda : celdas.subList(1, celdas.size())) {
                tramo.add(celda.subList(Math.min(desde, celda.size()), Math.min(hasta, celda.size())));
            }
            return new FilaPdf(tramo);
        }
    }
}
