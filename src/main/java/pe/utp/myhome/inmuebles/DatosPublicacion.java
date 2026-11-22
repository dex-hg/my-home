package pe.utp.myhome.inmuebles;

import java.math.BigDecimal;

public record DatosPublicacion(String titulo, String zonaSjl, String direccionReferencia,
                                BigDecimal precioMensualSoles, BigDecimal garantiaSoles,
                                Integer areaM2, Integer habitaciones, String tipoAcreditacion,
                                String codigoDocumento, String perfilFamiliar, Integer cantidadMaxHijos,
                                Integer cantidadMaxMascotas, String especiePermitida,
                                String tipoOperacion, String imagenUrl, String reglaAreasComunes,
                                Double latitud, Double longitud, Boolean confirmarUbicacion, DatosFichaVivienda ficha) {
    public static DatosPublicacion desde(Inmueble inmueble) {
        return new DatosPublicacion(inmueble.getTitulo(), inmueble.getZonaSjl(), inmueble.getDireccionReferencia(),
                inmueble.getPrecioMensualSoles(), inmueble.getGarantiaSoles(), inmueble.getAreaM2(), inmueble.getHabitaciones(),
                inmueble.getTipoAcreditacion(), inmueble.getCodigoDocumento(), inmueble.getPerfilFamiliar(),
                inmueble.getCantidadMaxHijos(), inmueble.getCantidadMaxMascotas(), inmueble.getEspeciePermitida(),
                inmueble.getTipoOperacion(), inmueble.getImagenUrl(), inmueble.getReglaAreasComunes(),
                inmueble.isUbicacionConfirmada() ? inmueble.getLatitud() : null,
                inmueble.isUbicacionConfirmada() ? inmueble.getLongitud() : null, inmueble.isUbicacionConfirmada(),
                DatosFichaVivienda.desde(inmueble.getFichaVivienda()));
    }
}
