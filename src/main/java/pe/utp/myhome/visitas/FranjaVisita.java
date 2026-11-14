package pe.utp.myhome.visitas;

import jakarta.persistence.Embeddable;
import java.time.LocalDate;
import java.time.LocalTime;

@Embeddable
record FranjaVisita(Integer diaSemana, LocalDate fecha, Integer inicioMinuto, Integer finMinuto) {
    static FranjaVisita semanal(int dia, int inicio, int fin) {
        return new FranjaVisita(dia, null, inicio, fin);
    }

    static FranjaVisita cerrada(LocalDate fecha) {
        return new FranjaVisita(null, fecha, null, null);
    }

    String inicioVisible() { return horaVisible(inicioMinuto); }
    String finVisible() { return horaVisible(finMinuto); }

    private static String horaVisible(Integer minuto) {
        if (minuto == null) { return ""; }
        return minuto == 1440 ? "24:00" : LocalTime.ofSecondOfDay(minuto * 60L).toString();
    }
}
