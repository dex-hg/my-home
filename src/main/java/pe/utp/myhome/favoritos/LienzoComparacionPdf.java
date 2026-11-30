package pe.utp.myhome.favoritos;

import java.awt.Color;
import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

final class LienzoComparacionPdf {
    static final float MARGEN = 36;
    static final float DISTANCIA_INICIO = 96;
    static final Color TINTA = new Color(0x192a24);
    static final Color VERDE = new Color(0x164b3c);
    static final Color ENCABEZADO = new Color(0xe6eee8);
    static final Color ETIQUETA = new Color(0xf5f7f4);
    static final Color BORDE = new Color(0xdce2d9);

    private LienzoComparacionPdf() { }

    static void encabezar(PDPageContentStream lienzo, PDType0Font fuente, PDRectangle hoja, String titulo) throws IOException {
        escribir(lienzo, fuente, List.of("My Home"), MARGEN, hoja.getHeight() - 45, 12, 15, VERDE);
        escribir(lienzo, fuente, List.of(titulo), MARGEN, hoja.getHeight() - 76, 24, 15, TINTA);
        lienzo.setStrokingColor(BORDE);
        lienzo.setLineWidth(0.55f);
    }

    static void numerar(PDPageContentStream lienzo, PDType0Font fuente, PDRectangle hoja, int numero, int total) throws IOException {
        String pie = "Página " + numero + " de " + total;
        escribir(lienzo, fuente, List.of(pie), hoja.getWidth() - MARGEN - anchoTexto(pie, fuente, 9), 20, 9, 12, VERDE);
    }

    static void recuadro(PDPageContentStream lienzo, float izquierda, float superior, float ancho,
                         float alto, Color fondo) throws IOException {
        lienzo.setNonStrokingColor(fondo);
        lienzo.addRect(izquierda, superior - alto, ancho, alto);
        lienzo.fillAndStroke();
    }

    static void escribir(PDPageContentStream lienzo, PDType0Font fuente, List<String> lineas, float izquierda,
                         float altura, float tamano, float interlineado, Color color) throws IOException {
        if (lineas.isEmpty()) { return; }
        lienzo.setNonStrokingColor(color);
        lienzo.beginText();
        lienzo.setFont(fuente, tamano);
        lienzo.setLeading(interlineado);
        lienzo.newLineAtOffset(izquierda, altura);
        for (String linea : lineas) {
            lienzo.showText(linea);
            lienzo.newLine();
        }
        lienzo.endText();
    }

    static List<String> ajustar(String valor, PDType0Font fuente, float anchoDisponible, float tamano) throws IOException {
        String normalizado = Normalizer.normalize(valor, Normalizer.Form.NFC).replaceAll("(?U)\\s+", " ").strip();
        var visible = new StringBuilder();
        var caracteres = fuente.getCmapLookup();
        normalizado.codePoints().filter(caracter -> !Character.isISOControl(caracter)
                && Character.getType(caracter) != Character.FORMAT)
                .forEach(caracter -> visible.appendCodePoint(caracteres.getGlyphId(caracter) != 0 ? caracter : '?'));
        String texto = visible.toString().strip();
        var lineas = new ArrayList<String>();
        int inicio = 0;
        while (inicio < texto.length()) {
            int fin = inicio;
            int separador = -1;
            float ancho = 0;
            while (fin < texto.length()) {
                int caracter = texto.codePointAt(fin);
                int siguiente = fin + Character.charCount(caracter);
                if (caracter == ' ') { separador = fin; }
                ancho += anchoTexto(texto.substring(fin, siguiente), fuente, tamano);
                if (ancho > anchoDisponible && fin > inicio) { break; }
                fin = siguiente;
            }
            int corte = fin < texto.length() && separador > inicio ? separador : fin;
            lineas.add(texto.substring(inicio, corte));
            inicio = corte < texto.length() && texto.charAt(corte) == ' ' ? corte + 1 : corte;
        }
        return lineas;
    }

    private static float anchoTexto(String texto, PDType0Font fuente, float tamano) throws IOException {
        return fuente.getStringWidth(texto) * tamano / 1000;
    }
}
