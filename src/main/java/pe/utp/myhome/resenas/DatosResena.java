package pe.utp.myhome.resenas;

public record DatosResena(Long idInmueble, String codigoContratoCerrado, Integer ptsComunicacion,
                          Integer ptsVeracidadFotos, Integer ptsTratoMascotas, Integer ptsInstalaciones,
                          Integer ptsSeguridadRuidoSjl, Integer ptsCumplimiento, String comentario) {
}
