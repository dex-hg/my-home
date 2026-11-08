package pe.utp.myhome.inmuebles;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.math.BigDecimal;

/** Mantiene el contrato de Thymeleaf y reduce lo que se serializa al mapa público. */
public final class DatosInmuebleVista {
    private final Inmueble inmueble;

    public DatosInmuebleVista(Inmueble inmueble) { this.inmueble = inmueble; }
    public Long getIdInmueble() { return inmueble.getIdInmueble(); }
    public String getTitulo() { return inmueble.getTitulo(); }
    public String getZonaSjl() { return inmueble.getZonaSjl(); }
    public String getSelloVerificacion() {
        return inmueble.getSelloVerificacion() == null ? "PENDIENTE DE VALIDACIÓN" : inmueble.getSelloVerificacion();
    }
    public BigDecimal getPrecioMensualSoles() { return inmueble.getPrecioMensualSoles(); }
    public int getCantidadMaxHijos() { return inmueble.capacidadHijos(); }
    public int getCantidadMaxMascotas() { return inmueble.capacidadMascotas(); }
    public Double getLatitud() {
        return ServicioInmuebles.aprobado(inmueble) && inmueble.getIdPropietario() != null ? inmueble.getLatitud() : null;
    }
    public Double getLongitud() {
        return ServicioInmuebles.aprobado(inmueble) && inmueble.getIdPropietario() != null ? inmueble.getLongitud() : null;
    }
    @JsonIgnore public String getTipoOperacion() { return inmueble.getTipoOperacion(); }
    @JsonIgnore public Long getVersion() { return inmueble.getVersion(); }
    @JsonIgnore public boolean isAlquilado() { return Inmueble.ALQUILADO.equals(inmueble.getEstadoDisponibilidad()); }
    @JsonIgnore public boolean isVisitable() { return ServicioInmuebles.habilitadoParaVisitas(inmueble); }
    @JsonIgnore public boolean isVerificado() { return ServicioInmuebles.aprobado(inmueble); }
    @JsonIgnore public boolean isRechazado() { return Inmueble.RECHAZADO.equals(inmueble.getSelloVerificacion()); }
    @JsonIgnore public String getEstadoRevision() {
        if (isVerificado()) { return "Aprobado"; }
        return isRechazado() ? "Rechazado" : "Pendiente";
    }
    @JsonIgnore public String getMotivoRechazo() { return inmueble.getMotivoRechazo(); }
    @JsonIgnore public boolean esPropio(Long cuenta) { return cuenta != null && cuenta.equals(inmueble.getIdPropietario()); }
    @JsonIgnore public String getDireccionReferencia() { return inmueble.getDireccionReferencia(); }
    @JsonIgnore public BigDecimal getGarantiaSoles() { return inmueble.getGarantiaSoles(); }
    @JsonIgnore public Integer getAreaM2() { return inmueble.getAreaM2(); }
    @JsonIgnore public Integer getHabitaciones() { return inmueble.getHabitaciones(); }
    @JsonIgnore public String getPropietarioNombre() { return inmueble.getPropietarioNombre(); }
    @JsonIgnore public String getTipoAcreditacion() { return inmueble.getTipoAcreditacion(); }
    @JsonIgnore public String getCodigoDocumento() { return inmueble.getCodigoDocumento(); }
    @JsonIgnore public String getPerfilFamiliar() { return inmueble.perfilVisible(); }
    @JsonIgnore public Boolean getAceptaMascotas() { return inmueble.getAceptaMascotas(); }
    @JsonIgnore public String getEspeciePermitida() { return inmueble.getEspeciePermitida(); }
    @JsonIgnore public String getReglaAreasComunes() { return inmueble.getReglaAreasComunes(); }
    @JsonIgnore public BigDecimal getPromedioResenas() { return inmueble.getPromedioResenas() == null ? BigDecimal.ZERO : inmueble.getPromedioResenas(); }
    @JsonIgnore public String getImagenUrl() { return inmueble.getImagenUrl(); }
}
