package pe.utp.myhome.visitas;

public record DatosReserva(Long idInmueble, String telefonoInquilino, String fechaHoraVisita,
                            String conPareja, String tieneHijos, Integer cantidadHijosCita,
                            String tieneMascotas, Integer cantidadMascotasCita) {
}
