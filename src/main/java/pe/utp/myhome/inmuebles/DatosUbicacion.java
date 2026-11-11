package pe.utp.myhome.inmuebles;

public record DatosUbicacion(Double latitud, Double longitud, Boolean confirmarUbicacion) {
    public static DatosUbicacion desde(Inmueble inmueble) {
        return new DatosUbicacion(inmueble.isUbicacionConfirmada() ? inmueble.getLatitud() : null,
                inmueble.isUbicacionConfirmada() ? inmueble.getLongitud() : null, false);
    }
}
