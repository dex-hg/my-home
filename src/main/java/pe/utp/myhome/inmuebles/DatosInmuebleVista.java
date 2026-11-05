package pe.utp.myhome.inmuebles;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import java.math.BigDecimal;
import pe.utp.myhome.model.Inmueble;

/** Mantiene el contrato de Thymeleaf y reduce lo que se serializa al mapa público. */
public final class DatosInmuebleVista {
    private final Inmueble inmueble;

    public DatosInmuebleVista(Inmueble inmueble) { this.inmueble = inmueble; }
    public Long getIdInmueble() { return inmueble.getIdInmueble(); }
    @JsonSerialize(using = SerializadorTextoHtml.class)
    public String getTitulo() { return inmueble.getTitulo(); }
    @JsonSerialize(using = SerializadorTextoHtml.class)
    public String getZonaSjl() { return inmueble.getZonaSjl(); }
    @JsonSerialize(using = SerializadorTextoHtml.class)
    public String getSelloVerificacion() {
        return inmueble.getSelloVerificacion() == null ? "PENDIENTE DE VALIDACIÓN" : inmueble.getSelloVerificacion();
    }
    public BigDecimal getPrecioMensualSoles() { return inmueble.getPrecioMensualSoles(); }
    public Integer getCantidadMaxHijos() { return inmueble.getCantidadMaxHijos() == null ? 0 : inmueble.getCantidadMaxHijos(); }
    public Integer getCantidadMaxMascotas() { return inmueble.getCantidadMaxMascotas() == null ? 0 : inmueble.getCantidadMaxMascotas(); }
    public Double getLatitud() {
        return ServicioInmuebles.aprobado(inmueble) && inmueble.getIdPropietario() != null ? inmueble.getLatitud() : null;
    }
    public Double getLongitud() {
        return ServicioInmuebles.aprobado(inmueble) && inmueble.getIdPropietario() != null ? inmueble.getLongitud() : null;
    }
    @JsonIgnore public String getTipoOperacion() { return inmueble.getTipoOperacion(); }
    @JsonIgnore public String getDireccionReferencia() { return inmueble.getDireccionReferencia(); }
    @JsonIgnore public BigDecimal getGarantiaSoles() { return inmueble.getGarantiaSoles(); }
    @JsonIgnore public Integer getAreaM2() { return inmueble.getAreaM2(); }
    @JsonIgnore public Integer getHabitaciones() { return inmueble.getHabitaciones(); }
    @JsonIgnore public String getPropietarioNombre() { return inmueble.getPropietarioNombre(); }
    @JsonIgnore public String getTipoAcreditacion() { return inmueble.getTipoAcreditacion(); }
    @JsonIgnore public String getCodigoDocumento() { return inmueble.getCodigoDocumento(); }
    @JsonIgnore public String getPerfilFamiliar() { return inmueble.getPerfilFamiliar() == null ? "" : inmueble.getPerfilFamiliar(); }
    @JsonIgnore public Boolean getAceptaMascotas() { return inmueble.getAceptaMascotas(); }
    @JsonIgnore public String getEspeciePermitida() { return inmueble.getEspeciePermitida(); }
    @JsonIgnore public String getReglaAreasComunes() { return inmueble.getReglaAreasComunes(); }
    @JsonIgnore public BigDecimal getPromedioResenas() { return inmueble.getPromedioResenas() == null ? BigDecimal.ZERO : inmueble.getPromedioResenas(); }
    @JsonIgnore public String getImagenUrl() { return inmueble.getImagenUrl(); }
}
