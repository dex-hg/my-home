package pe.utp.myhome.visitas;

import java.time.LocalDate;
import pe.utp.myhome.compartido.ExcepcionOperacion;

public record DatosReserva(Long idInmueble, String telefonoInquilino, String fechaHoraVisita,
                            String conPareja, String tieneHijos, Integer cantidadHijosCita,
                            String tieneMascotas, Integer cantidadMascotasCita) {
    public LocalDate diaIngresado() {
        try {
            return CalendarioVisitas.leerInicio(fechaHoraVisita).toLocalDate();
        } catch (ExcepcionOperacion excepcion) {
            return null;
        }
    }
}
