package pe.utp.myhome.visitas;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Comparator;
import java.util.Objects;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import pe.utp.myhome.compartido.ExcepcionOperacion;

public final class CalendarioVisitas {
    private static final ZoneId ZONA = ZoneId.of("America/Lima");
    static final int DIAS_RESERVABLES = 28;
    static final int MINUTOS_POR_VISITA = 45;
    public static final int MAXIMO_FRANJAS_POR_DIA = 1440 / MINUTOS_POR_VISITA;
    static final List<FranjaVisita> SEMANA_PREDETERMINADA = List.of(
            FranjaVisita.semanal(6, 630, 675), FranjaVisita.semanal(6, 930, 975),
            FranjaVisita.semanal(7, 660, 705), FranjaVisita.semanal(7, 960, 1005));
    private static final DateTimeFormatter FECHA = DateTimeFormatter
            .ofPattern("EEEE d 'de' MMMM 'de' uuuu", Locale.forLanguageTag("es-PE"));
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private CalendarioVisitas() { }

    public static OffsetDateTime ahora() { return OffsetDateTime.now(ZONA); }

    static OffsetDateTime finVentana(OffsetDateTime ahora) {
        return enLima(ahora).plusDays(DIAS_RESERVABLES);
    }

    static OffsetDateTime enLima(OffsetDateTime fecha) { return fecha.atZoneSameInstant(ZONA).toOffsetDateTime(); }

    static List<OffsetDateTime> turnosDe(LocalDate fecha, DisponibilidadVisitas disponibilidad) {
        List<FranjaVisita> franjas = disponibilidad.franjas();
        List<FranjaVisita> excepcion = franjas.stream().filter(franja -> fecha.equals(franja.fecha())).toList();
        Stream<FranjaVisita> aplicables = excepcion.isEmpty()
                ? (disponibilidad.horarioPropio() ? franjas : SEMANA_PREDETERMINADA).stream()
                    .filter(franja -> Objects.equals(franja.diaSemana(), fecha.getDayOfWeek().getValue()))
                : excepcion.stream();
        return aplicables.filter(franja -> franja.inicioMinuto() != null)
                .sorted(Comparator.comparing(FranjaVisita::inicioMinuto))
                .flatMap(franja -> IntStream.iterate(franja.inicioMinuto(),
                                minuto -> minuto + MINUTOS_POR_VISITA <= franja.finMinuto(), minuto -> minuto + MINUTOS_POR_VISITA)
                        .mapToObj(minuto -> fecha.atTime(LocalTime.ofSecondOfDay(minuto * 60L)).atZone(ZONA).toOffsetDateTime()))
                .toList();
    }

    static OffsetDateTime leerInicio(String valor) {
        if (valor != null && valor.length() <= 40) {
            try {
                return enLima(OffsetDateTime.parse(valor));
            } catch (DateTimeParseException ignorada) { }
        }
        throw ExcepcionOperacion.datosInvalidos("Selecciona un día y una hora del calendario.");
    }

    static String diaVisible(LocalDate fecha) { return FECHA.format(fecha); }

    static String horaVisible(OffsetDateTime inicio) {
        OffsetDateTime fin = inicio.plusMinutes(MINUTOS_POR_VISITA);
        return HORA.format(inicio) + " a " + (fin.toLocalTime().equals(LocalTime.MIDNIGHT) ? "24:00" : HORA.format(fin));
    }

    static String etiqueta(OffsetDateTime inicio) {
        OffsetDateTime lima = enLima(inicio);
        return diaVisible(lima.toLocalDate()) + ", " + horaVisible(lima);
    }
}
