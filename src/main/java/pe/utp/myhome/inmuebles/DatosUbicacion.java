package pe.utp.myhome.inmuebles;

public record DatosUbicacion(Double latitud, Double longitud, Boolean confirmarUbicacion, String direccionReferencia) {
    public DatosUbicacion(Double latitud, Double longitud, Boolean confirmarUbicacion) {
        this(latitud, longitud, confirmarUbicacion, null);
    }

    public static DatosUbicacion desde(Inmueble inmueble) {
        return new DatosUbicacion(inmueble.isUbicacionConfirmada() ? inmueble.getLatitud() : null,
                inmueble.isUbicacionConfirmada() ? inmueble.getLongitud() : null, false, inmueble.getDireccionReferencia());
    }
}
