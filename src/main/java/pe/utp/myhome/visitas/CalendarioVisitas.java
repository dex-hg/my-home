package pe.utp.myhome.visitas;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import pe.utp.myhome.compartido.ExcepcionOperacion;

public final class CalendarioVisitas {
    private static final ZoneId ZONA = ZoneId.of("America/Lima");
    private static final int DIAS_RESERVABLES = 28;
    private static final int MINUTOS_POR_VISITA = 45;
    private static final Map<DayOfWeek, List<LocalTime>> HORARIOS = Map.of(
            DayOfWeek.SATURDAY, List.of(LocalTime.of(10, 30), LocalTime.of(15, 30)),
            DayOfWeek.SUNDAY, List.of(LocalTime.of(11, 0), LocalTime.of(16, 0)));
    private static final DateTimeFormatter FECHA = DateTimeFormatter
            .ofPattern("EEEE d 'de' MMMM 'de' uuuu, HH:mm", Locale.forLanguageTag("es-PE"));
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private CalendarioVisitas() { }

    public static OffsetDateTime ahora() { return OffsetDateTime.now(ZONA); }

    static List<OffsetDateTime> turnos(OffsetDateTime ahora) {
        var hoy = ahora.atZoneSameInstant(ZONA).toLocalDate();
        return hoy.datesUntil(hoy.plusDays(DIAS_RESERVABLES + 1))
                .flatMap(fecha -> HORARIOS.getOrDefault(fecha.getDayOfWeek(), List.of()).stream()
                        .map(hora -> fecha.atTime(hora).atZone(ZONA).toOffsetDateTime()))
                .filter(inicio -> inicio.isAfter(ahora))
                .toList();
    }

    static OffsetDateTime validar(String valor, OffsetDateTime ahora) {
        if (valor != null && valor.length() <= 40) {
            try {
                OffsetDateTime solicitado = OffsetDateTime.parse(valor);
                for (OffsetDateTime turno : turnos(ahora)) {
                    if (turno.isEqual(solicitado)) { return turno; }
                }
            } catch (DateTimeParseException excepcion) {
                throw ExcepcionOperacion.datosInvalidos("Selecciona una fecha y un horario del calendario.");
            }
        }
        throw ExcepcionOperacion.datosInvalidos("Selecciona un horario futuro dentro de las próximas cuatro semanas.");
    }

    static String etiqueta(OffsetDateTime inicio) {
        var inicioLima = inicio.atZoneSameInstant(ZONA);
        return FECHA.format(inicioLima) + " a " + HORA.format(inicioLima.plusMinutes(MINUTOS_POR_VISITA));
    }
}
