package pe.utp.myhome.alquileres;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;

public record CondicionesAlquiler(LocalDate inicio, LocalDate fin, String detalle) {
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale.forLanguageTag("es-PE"));

    public CondicionesAlquiler {
        validarFechas(inicio, fin);
        detalle = Validaciones.texto(detalle, 1, 1000, "condiciones del alquiler");
    }

    static void validarFechas(LocalDate inicio, LocalDate fin) {
        if (inicio == null || fin == null || inicio.getYear() < 1900 || fin.getYear() > 9999 || fin.isBefore(inicio)) {
            throw ExcepcionOperacion.datosInvalidos("Ingresa las dos fechas acordadas. El término debe ser igual o posterior al inicio.");
        }
    }

    static String formatearDia(LocalDate dia) { return dia == null ? "Pendiente de completar" : DIA.format(dia); }
}
