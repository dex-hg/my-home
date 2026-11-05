package pe.utp.myhome.inmuebles;

import java.math.BigDecimal;

public record DatosPublicacion(String titulo, String zonaSjl, String direccionReferencia,
                                BigDecimal precioMensualSoles, BigDecimal garantiaSoles,
                                Integer areaM2, Integer habitaciones, String tipoAcreditacion,
                                String codigoDocumento, String perfilFamiliar, Integer cantidadMaxHijos,
                                Integer cantidadMaxMascotas, String especiePermitida,
                                String tipoOperacion, String imagenUrl, String reglaAreasComunes) {
}
