package pe.utp.myhome.inmuebles;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public record CostosAlquiler(BigDecimal renta, BigDecimal garantia, Importe mensualFijo, Importe desembolsoInicial) {
    public record Importe(BigDecimal declarado, boolean completo) { }

    static CostosAlquiler de(Inmueble anuncio) {
        BigDecimal renta = anuncio.getPrecioMensualSoles();
        BigDecimal garantia = anuncio.getGarantiaSoles();
        FichaVivienda ficha = anuncio.getFichaVivienda() == null ? FichaVivienda.VACIA : anuncio.getFichaVivienda();
        var mensual = new ArrayList<BigDecimal>();
        mensual.add(renta);
        mensual.add(ficha.mantenimientoSoles());
        for (var servicio : ficha.servicios()) {
            mensual.add(servicio.servicio() == null ? null : servicio.servicio().importeFijo());
        }
        return new CostosAlquiler(renta, garantia, sumar(mensual), sumar(Arrays.asList(garantia, ficha.adelantoSoles())));
    }

    private static Importe sumar(List<BigDecimal> importes) {
        BigDecimal suma = null;
        boolean completo = true;
        for (BigDecimal valor : importes) {
            if (valor == null) { completo = false; }
            else { suma = suma == null ? valor : suma.add(valor); }
        }
        return new Importe(suma, completo);
    }
}
