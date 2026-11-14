package pe.utp.myhome.visitas;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import pe.utp.myhome.compartido.ExcepcionOperacion;

public record DatosDisponibilidad(String modalidad, EntradaDia lunes, EntradaDia martes, EntradaDia miercoles,
                                  EntradaDia jueves, EntradaDia viernes, EntradaDia sabado, EntradaDia domingo) {
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT);

    public record EntradaDia(List<String> inicios, List<String> fines) { }

    public record DatosExcepcion(String fecha, String modalidad, EntradaDia franjas) {
        LocalDate fechaValidada() {
            if (fecha != null && fecha.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
                try {
                    return LocalDate.parse(fecha);
                } catch (DateTimeParseException ignorada) { }
            }
            throw ExcepcionOperacion.datosInvalidos("Selecciona una fecha válida.");
        }

        List<FranjaVisita> franjasValidadas(LocalDate fechaValidada) {
            if ("cerrar".equals(modalidad)) { return List.of(FranjaVisita.cerrada(fechaValidada)); }
            if ("horario".equals(modalidad)) {
                var horario = leerFranjas(franjas, null, fechaValidada, "la fecha seleccionada");
                if (horario.isEmpty()) { throw ExcepcionOperacion.datosInvalidos("Añade al menos una franja para definir el horario especial."); }
                return horario;
            }
            throw ExcepcionOperacion.datosInvalidos("Selecciona qué ocurre en la fecha de excepción.");
        }
    }

    List<FranjaVisita> franjasValidadas() {
        if ("predeterminado".equals(modalidad)) { return List.of(); }
        if (!"propio".equals(modalidad)) { throw ExcepcionOperacion.datosInvalidos("Selecciona un horario semanal."); }
        EntradaDia[] semana = { lunes, martes, miercoles, jueves, viernes, sabado, domingo };
        List<FranjaVisita> salida = new ArrayList<>();
        for (DiaSemana dia : DiaSemana.values()) {
            salida.addAll(leerFranjas(semana[dia.ordinal()], dia.numero(), null, dia.etiqueta));
        }
        return salida;
    }

    public EntradaDia entrada(String campo) {
        return switch (campo) {
            case "lunes" -> lunes;
            case "martes" -> martes;
            case "miercoles" -> miercoles;
            case "jueves" -> jueves;
            case "viernes" -> viernes;
            case "sabado" -> sabado;
            case "domingo" -> domingo;
            default -> throw new IllegalArgumentException("Día desconocido.");
        };
    }

    enum DiaSemana {
        LUNES("lunes", "Lunes"), MARTES("martes", "Martes"), MIERCOLES("miercoles", "Miércoles"),
        JUEVES("jueves", "Jueves"), VIERNES("viernes", "Viernes"), SABADO("sabado", "Sábado"),
        DOMINGO("domingo", "Domingo");

        final String campo;
        final String etiqueta;

        DiaSemana(String campo, String etiqueta) {
            this.campo = campo;
            this.etiqueta = etiqueta;
        }

        int numero() { return ordinal() + 1; }
    }

    private static List<FranjaVisita> leerFranjas(EntradaDia entrada, Integer dia, LocalDate fecha, String etiqueta) {
        if (entrada == null) { return List.of(); }
        List<String> inicios = entrada.inicios() == null ? List.of() : entrada.inicios();
        List<String> fines = entrada.fines() == null ? List.of() : entrada.fines();
        if (inicios.size() != fines.size() || inicios.size() > CalendarioVisitas.MAXIMO_FRANJAS_POR_DIA) {
            throw ExcepcionOperacion.datosInvalidos("Revisa las franjas de " + etiqueta + ".");
        }
        List<FranjaVisita> franjas = new ArrayList<>();
        for (int indice = 0; indice < inicios.size(); indice++) {
            String inicio = Objects.toString(inicios.get(indice), "").strip();
            String fin = Objects.toString(fines.get(indice), "").strip();
            if (inicio.isEmpty() && fin.isEmpty()) { continue; }
            int horaInicio = minuto(inicio, false, etiqueta);
            int horaFin = minuto(fin, true, etiqueta);
            if (horaFin - horaInicio < CalendarioVisitas.MINUTOS_POR_VISITA) {
                throw ExcepcionOperacion.datosInvalidos("Cada franja de " + etiqueta + " debe durar al menos 45 minutos en el mismo día.");
            }
            franjas.add(new FranjaVisita(dia, fecha, horaInicio, horaFin));
        }
        franjas.sort(Comparator.comparing(FranjaVisita::inicioMinuto));
        for (int indice = 1; indice < franjas.size(); indice++) {
            if (franjas.get(indice).inicioMinuto() < franjas.get(indice - 1).finMinuto()) {
                throw ExcepcionOperacion.datosInvalidos("Las franjas de " + etiqueta + " se superponen.");
            }
        }
        return franjas;
    }

    private static int minuto(String hora, boolean fin, String etiqueta) {
        if (fin && "24:00".equals(hora)) { return 1440; }
        if (hora.matches("[0-9]{2}:[0-9]{2}")) {
            try {
                return LocalTime.parse(hora, HORA).toSecondOfDay() / 60;
            } catch (DateTimeParseException ignorada) { }
        }
        throw ExcepcionOperacion.datosInvalidos("Escribe las horas de " + etiqueta + " en formato de 24 horas (HH:mm).");
    }
}
