package pe.utp.myhome.favoritos;

import java.awt.Color;
import java.io.IOException;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.favoritos.ServicioFavoritos.Guardado;
import pe.utp.myhome.inmuebles.ServicioVivienda;
import static pe.utp.myhome.favoritos.LienzoComparacionPdf.*;
import static pe.utp.myhome.favoritos.TablaComparacionFavoritos.POR_CONFIRMAR;
import static pe.utp.myhome.favoritos.TablaComparacionFavoritos.moneda;

final class PaginaDetallesComparacionPdf {
    private static final float RELLENO = 10;
    private static final float SEPARACION = 12;
    private static final float SEPARACION_SECCION = 7;

    private PaginaDetallesComparacionPdf() { }

    record Exportador(String nombre, String perfil, String correo, String telefono) {
        static Exportador de(Usuario cuenta) {
            String perfil = switch (cuenta.getRol()) {
                case "INQUILINO" -> "Inquilino";
                case "PROPIETARIO" -> "Propietario";
                case "REPRESENTANTE" -> "Representante";
                case "ADMIN" -> "Administración";
                default -> "Cuenta de My Home";
            };
            return new Exportador(cuenta.getNombreCompleto(), perfil, cuenta.getCorreo(), cuenta.getTelefono());
        }

        List<String> datos() {
            var datos = new ArrayList<>(List.of("Nombre · " + nombre, "Perfil · " + perfil, "Correo · " + correo));
            if (telefono != null && !telefono.isBlank()) { datos.add("Teléfono · " + telefono); }
            return datos;
        }
    }

    static void dibujar(PDDocument documento, PDType0Font fuente, List<Guardado> anuncios, Exportador exportador,
                        int total) throws IOException {
        var formato = TablaComparacionFavoritos.formatoMoneda();
        var fichas = anuncios.stream().map(anuncio -> ficha(anuncio, formato)).toList();
        var disposicion = disponer(fichas, exportador.datos(), fuente);
        var hoja = disposicion.hoja();
        var pagina = new PDPage(hoja);
        documento.addPage(pagina);
        try (var lienzo = new PDPageContentStream(documento, pagina)) {
            encabezar(lienzo, fuente, hoja, "Detalles de los inmuebles");
            float superior = hoja.getHeight() - DISTANCIA_INICIO;
            float izquierda = MARGEN;
            for (var ficha : disposicion.fichas()) {
                dibujarFicha(lienzo, fuente, ficha, disposicion, izquierda, superior);
                izquierda += disposicion.anchoFicha() + SEPARACION;
            }
            dibujarExportador(lienzo, fuente, disposicion, superior - disposicion.altoFichas() - SEPARACION);
            numerar(lienzo, fuente, hoja, total, total);
        }
    }

    private static Ficha ficha(Guardado guardado, DecimalFormat formato) {
        var anuncio = guardado.anuncio();
        var titulo = List.of(guardado.titulo());
        if (anuncio == null) { return new Ficha(titulo, List.of(guardado.estado()), List.of()); }

        var vivienda = anuncio.getDatosVivienda();
        var datos = new ArrayList<>(List.of(
                "Propietario o representante · " + valorPublico(anuncio.getPropietarioNombre()),
                "Zona · " + anuncio.getZonaSjl(),
                "Dirección de referencia · " + valorPublico(anuncio.getDireccionReferencia()),
                "Superficie · " + anuncio.getAreaM2() + " m²   ·   Habitaciones · " + anuncio.getHabitaciones()));
        if (vivienda.banoCuarto() != null) { datos.add("Baño del cuarto · " + vivienda.banoCuarto().getEtiqueta()); }
        if (vivienda.espaciosCompartidos() != null && !vivienda.espaciosCompartidos().isBlank()) {
            datos.add("Espacios compartidos · " + vivienda.espaciosCompartidos());
        }

        var gastos = new ArrayList<>(List.of(
                "Mantenimiento mensual · " + moneda(vivienda.mantenimientoSoles(), formato),
                "Garantía · " + moneda(anuncio.getCostos().garantia(), formato),
                "Adelanto · " + moneda(vivienda.adelantoSoles(), formato)));
        for (var servicio : vivienda.servicios()) {
            gastos.add(servicio.nombre() + " · " + cobro(servicio.servicio(), formato));
        }
        return new Ficha(titulo, datos, gastos);
    }

    private static String valorPublico(String valor) { return valor == null || valor.isBlank() ? "Por consultar" : valor; }

    private static String cobro(ServicioVivienda servicio, DecimalFormat formato) {
        if (servicio == null || servicio.cobro() == null) { return POR_CONFIRMAR; }
        if (servicio.cobro() == ServicioVivienda.Cobro.FIJO) {
            return servicio.importe() == null ? POR_CONFIRMAR : moneda(servicio.importe(), formato) + " al mes";
        }
        return servicio.cobro().getEtiqueta();
    }

    private static Disposicion disponer(List<Ficha> fichas, List<String> exportador, PDType0Font fuente) throws IOException {
        for (var papel : List.of(PDRectangle.A4, PDRectangle.A3)) {
            var hoja = new PDRectangle(papel.getHeight(), papel.getWidth());
            float anchoInterior = hoja.getWidth() - 2 * MARGEN;
            float anchoFicha = (anchoInterior - (fichas.size() - 1) * SEPARACION) / fichas.size();
            float anchoTexto = anchoFicha - 2 * RELLENO;
            for (float tamano = 11; tamano >= 9; tamano -= 0.5f) {
                var ajustadas = new ArrayList<Ficha>();
                for (var ficha : fichas) {
                    ajustadas.add(new Ficha(ajustar(ficha.titulo(), fuente, anchoTexto, tamano + 2),
                            ajustar(ficha.datos(), fuente, anchoTexto, tamano), ajustar(ficha.gastos(), fuente, anchoTexto, tamano)));
                }
                var cuenta = ajustar(exportador, fuente, anchoInterior - 2 * RELLENO, tamano);
                var disposicion = new Disposicion(hoja, anchoFicha, tamano, ajustadas, cuenta);
                if (disposicion.altoFichas() + SEPARACION + disposicion.altoExportador() <= hoja.getHeight() - DISTANCIA_INICIO - MARGEN) {
                    return disposicion;
                }
            }
        }
        throw new IOException("Los detalles de los inmuebles superan el alto de la página.");
    }

    private static List<String> ajustar(List<String> datos, PDType0Font fuente, float ancho, float tamano) throws IOException {
        var lineas = new ArrayList<String>();
        for (String dato : datos) { lineas.addAll(LienzoComparacionPdf.ajustar(dato, fuente, ancho, tamano)); }
        return lineas;
    }

    private static void dibujarFicha(PDPageContentStream lienzo, PDType0Font fuente, Ficha ficha, Disposicion disposicion,
                                     float izquierda, float superior) throws IOException {
        float tamano = disposicion.tamano();
        float paso = disposicion.paso();
        float textoIzquierda = izquierda + RELLENO;
        float altoTitulo = disposicion.altoTitulos();
        recuadro(lienzo, izquierda, superior, disposicion.anchoFicha(), disposicion.altoFichas(), Color.WHITE);
        recuadro(lienzo, izquierda, superior, disposicion.anchoFicha(), altoTitulo, ENCABEZADO);
        escribir(lienzo, fuente, ficha.titulo(), textoIzquierda, superior - RELLENO - tamano - 2, tamano + 2,
                disposicion.pasoTitulo(), VERDE);
        float textoAltura = superior - altoTitulo - RELLENO - tamano;
        escribir(lienzo, fuente, ficha.datos(), textoIzquierda, textoAltura, tamano, paso, TINTA);
        if (!ficha.gastos().isEmpty()) {
            float gastosAltura = textoAltura - ficha.datos().size() * paso - SEPARACION_SECCION;
            escribir(lienzo, fuente, List.of("Gastos y servicios"), textoIzquierda, gastosAltura, tamano, paso, VERDE);
            escribir(lienzo, fuente, ficha.gastos(), textoIzquierda, gastosAltura - paso, tamano, paso, TINTA);
        }
    }

    private static void dibujarExportador(PDPageContentStream lienzo, PDType0Font fuente, Disposicion disposicion,
                                          float superior) throws IOException {
        float tamano = disposicion.tamano();
        recuadro(lienzo, MARGEN, superior, disposicion.hoja().getWidth() - 2 * MARGEN, disposicion.altoExportador(), ETIQUETA);
        float textoAltura = superior - RELLENO - tamano - 2;
        escribir(lienzo, fuente, List.of("Datos de quien exportó"), MARGEN + RELLENO, textoAltura, tamano + 2,
                disposicion.pasoTitulo(), VERDE);
        escribir(lienzo, fuente, disposicion.exportador(), MARGEN + RELLENO, textoAltura - disposicion.pasoTitulo(), tamano,
                disposicion.paso(), TINTA);
    }

    private record Ficha(List<String> titulo, List<String> datos, List<String> gastos) { }

    private record Disposicion(PDRectangle hoja, float anchoFicha, float tamano, List<Ficha> fichas, List<String> exportador) {
        float paso() { return tamano + 3; }

        float pasoTitulo() { return tamano + 5; }

        float altoTitulos() {
            return 2 * RELLENO + fichas.stream().mapToInt(ficha -> ficha.titulo().size()).max().orElse(1) * pasoTitulo();
        }

        float altoFichas() {
            float alto = 0;
            for (var ficha : fichas) {
                float gastos = ficha.gastos().isEmpty() ? 0 : SEPARACION_SECCION + (ficha.gastos().size() + 1) * paso();
                alto = Math.max(alto, ficha.datos().size() * paso() + gastos);
            }
            return altoTitulos() + 2 * RELLENO + alto;
        }

        float altoExportador() { return 2 * RELLENO + pasoTitulo() + exportador.size() * paso(); }
    }
}
