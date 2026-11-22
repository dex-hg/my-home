package pe.utp.myhome.inmuebles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import org.springframework.format.annotation.DateTimeFormat;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.inmuebles.FichaVivienda.BanoCuarto;

public record DatosFichaVivienda(String tipoVivienda, Integer banos, String banoCuarto, String espaciosCompartidos,
                                BigDecimal mantenimientoSoles, BigDecimal adelantoSoles,
                                @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaDisponible,
                                String cobroAgua, BigDecimal importeAgua, String cobroLuz, BigDecimal importeLuz,
                                String cobroInternet, BigDecimal importeInternet, String cobroGas, BigDecimal importeGas) {
    private static final DatosFichaVivienda VACIA = desde(FichaVivienda.VACIA);

    public static DatosFichaVivienda desde(FichaVivienda ficha) {
        if (ficha == null) { return VACIA; }
        return new DatosFichaVivienda(nombre(ficha.tipoVivienda()), ficha.banos(), nombre(ficha.banoCuarto()), ficha.espaciosCompartidos(),
                ficha.mantenimientoSoles(), ficha.adelantoSoles(), ficha.fechaDisponible(),
                modo(ficha.agua()), importe(ficha.agua()), modo(ficha.luz()), importe(ficha.luz()),
                modo(ficha.internet()), importe(ficha.internet()), modo(ficha.gas()), importe(ficha.gas()));
    }

    static FichaVivienda validar(DatosFichaVivienda datos, Integer area, Integer habitaciones, boolean tipoObligatorio) {
        return (datos == null ? VACIA : datos).validar(area, habitaciones, tipoObligatorio);
    }

    private FichaVivienda validar(Integer area, Integer habitaciones, boolean tipoObligatorio) {
        TipoVivienda tipo = TipoVivienda.leer(tipoVivienda);
        if (tipo == null && tipoObligatorio) { throw ExcepcionOperacion.datosInvalidos("Selecciona el tipo de vivienda."); }
        int minimo = tipo == null ? 20 : tipo.getAreaMinima();
        if (area == null || area < minimo || area > 500) {
            throw ExcepcionOperacion.datosInvalidos("Ingresa un área de " + minimo + " a 500 m² para este tipo de vivienda.");
        }
        boolean cuarto = tipo == TipoVivienda.CUARTO;
        Validaciones.numero(habitaciones, 1, cuarto ? 1 : 10, "habitaciones");
        if (banos != null) { Validaciones.numero(banos, 1, 10, "baños"); }
        if (fechaDisponible != null && (fechaDisponible.getYear() < 1900 || fechaDisponible.getYear() > 9999)) {
            throw ExcepcionOperacion.datosInvalidos("Ingresa una fecha de mudanza válida.");
        }
        BanoCuarto bano = cuarto ? BanoCuarto.valueOf(Validaciones.opcion(banoCuarto, Set.of("PRIVADO", "COMPARTIDO"), "baño del cuarto")) : null;
        String espacios = cuarto ? Validaciones.texto(espaciosCompartidos, 3, 220, "espacios compartidos") : null;
        if (!cuarto && ((banoCuarto != null && !banoCuarto.isBlank()) || (espaciosCompartidos != null && !espaciosCompartidos.isBlank()))) {
            throw ExcepcionOperacion.datosInvalidos("Indica el baño del cuarto y los espacios compartidos únicamente para un cuarto.");
        }
        var ficha = new FichaVivienda(tipo, banos, bano, espacios, importeOpcional(mantenimientoSoles, "mantenimiento"),
                importeOpcional(adelantoSoles, "adelanto"), fechaDisponible, ServicioVivienda.validar(cobroAgua, importeAgua, "agua"),
                ServicioVivienda.validar(cobroLuz, importeLuz, "luz"), ServicioVivienda.validar(cobroInternet, importeInternet, "internet"),
                ServicioVivienda.validar(cobroGas, importeGas, "gas"));
        return FichaVivienda.VACIA.equals(ficha) ? null : ficha;
    }

    private static BigDecimal importeOpcional(BigDecimal valor, String campo) {
        return valor == null ? null : ImportesVivienda.validar(valor, true, campo);
    }

    private static String nombre(Enum<?> valor) { return valor == null ? null : valor.name(); }
    private static String modo(ServicioVivienda servicio) { return servicio == null ? null : nombre(servicio.cobro()); }
    private static BigDecimal importe(ServicioVivienda servicio) { return servicio == null ? null : servicio.importe(); }
}
