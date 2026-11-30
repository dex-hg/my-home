package pe.utp.myhome.favoritos;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import pe.utp.myhome.favoritos.ServicioFavoritos.Guardado;
import pe.utp.myhome.inmuebles.CostosAlquiler;
import pe.utp.myhome.inmuebles.DatosInmuebleVista;

public record TablaComparacionFavoritos(List<Guardado> anuncios) {
    static final String POR_CONFIRMAR = "Por confirmar";
    private static final Celda SIN_DATOS = texto("Sin datos");

    public record Fila(String etiqueta, List<Celda> celdas) { }
    public record Celda(List<String> valores, String aclaracion, boolean total) { }

    public TablaComparacionFavoritos {
        anuncios = List.copyOf(anuncios);
    }

    public boolean exportable() { return anuncios.size() == ServicioFavoritos.MAXIMO_ANUNCIOS; }

    public List<Long> identificadores() { return anuncios.stream().map(Guardado::idInmueble).toList(); }

    public List<Fila> filas() {
        var formato = formatoMoneda();
        return List.of(
                fila("Renta al mes", anuncio -> texto(moneda(anuncio.getCostos().renta(), formato))),
                fila("Costo mensual fijo", anuncio -> total(anuncio.getCostos().mensualFijo(), formato)),
                fila("Desembolso inicial", anuncio -> total(anuncio.getCostos().desembolsoInicial(), formato)),
                fila("Tipo de vivienda", anuncio -> texto(anuncio.getTipoViviendaVisible())),
                fila("Mudanza desde", anuncio -> texto(anuncio.getMudanzaVisible())),
                fila("Baños", anuncio -> texto(Objects.toString(anuncio.getDatosVivienda().banos(), POR_CONFIRMAR))),
                fila("Convivencia", TablaComparacionFavoritos::convivencia));
    }

    private Fila fila(String etiqueta, Function<DatosInmuebleVista, Celda> contenido) {
        return new Fila(etiqueta, anuncios.stream()
                .map(guardado -> guardado.anuncio() == null ? SIN_DATOS : contenido.apply(guardado.anuncio()))
                .toList());
    }

    private static Celda texto(String valor) { return new Celda(List.of(valor), null, false); }

    static DecimalFormat formatoMoneda() {
        return new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
    }

    static String moneda(BigDecimal valor, DecimalFormat formato) {
        return valor == null ? POR_CONFIRMAR : "S/ " + formato.format(valor);
    }

    private static Celda total(CostosAlquiler.Importe importe, DecimalFormat formato) {
        if (importe.completo()) { return new Celda(List.of(moneda(importe.declarado(), formato)), null, true); }
        var valores = importe.declarado() != null && importe.declarado().signum() > 0
                ? List.of("Desde " + moneda(importe.declarado(), formato)) : List.<String>of();
        return new Celda(valores, POR_CONFIRMAR, true);
    }

    private static Celda convivencia(DatosInmuebleVista anuncio) {
        int cantidadHijos = anuncio.getCantidadMaxHijos();
        int cantidadMascotas = anuncio.getCantidadMaxMascotas();
        String hijos = cantidadHijos > 0
                ? "Admite hasta " + cantidadHijos + (cantidadHijos == 1 ? " hijo" : " hijos") : "No admite hijos";
        String mascotas = cantidadMascotas > 0
                ? "Admite hasta " + cantidadMascotas + (cantidadMascotas == 1 ? " mascota · " : " mascotas · ")
                        + valorO(anuncio.getEspeciePermitida(), "Especie por confirmar") : "No admite mascotas";
        return new Celda(List.of(anuncio.getPerfilFamiliar(), hijos, mascotas,
                valorO(anuncio.getReglaAreasComunes(), "Normas por confirmar")), null, false);
    }

    private static String valorO(String valor, String alternativo) {
        return valor == null || valor.isEmpty() ? alternativo : valor;
    }
}
