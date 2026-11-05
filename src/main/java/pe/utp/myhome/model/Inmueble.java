package pe.utp.myhome.model;

import jakarta.persistence.*;

@Entity
@Table(name = "inmuebles")
public class Inmueble {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idInmueble;

    private String titulo;
    private String tipoOperacion;
    private String zonaSjl;
    private String direccionReferencia;
    private Double precioMensualSoles;
    private Double garantiaSoles;

    @Column(name = "area_m2")
    private Integer areaM2;

    private Integer habitaciones;
    private String propietarioNombre;
    private String tipoAcreditacion;
    private String codigoDocumento;
    private String selloVerificacion;
    private String perfilFamiliar;
    private Integer cantidadMaxHijos;
    private Boolean aceptaMascotas;
    private String especiePermitida;
    private Integer cantidadMaxMascotas;
    private String reglaAreasComunes;
    private Double promedioResenas;
    private String imagenUrl;
    private Double latitud;
    private Double longitud;

    public Inmueble() {
    }

    public Inmueble(String titulo, String tipoOperacion, String zonaSjl, String direccionReferencia,
                    Double precioMensualSoles, Double garantiaSoles, Integer areaM2, Integer habitaciones,
                    String propietarioNombre, String tipoAcreditacion, String codigoDocumento,
                    String selloVerificacion, String perfilFamiliar, Integer cantidadMaxHijos,
                    Boolean aceptaMascotas, String especiePermitida,
                    Integer cantidadMaxMascotas, String reglaAreasComunes,
                    Double promedioResenas, String imagenUrl, Double latitud, Double longitud) {
        this.titulo = titulo;
        this.tipoOperacion = tipoOperacion;
        this.zonaSjl = zonaSjl;
        this.direccionReferencia = direccionReferencia;
        this.precioMensualSoles = precioMensualSoles;
        this.garantiaSoles = garantiaSoles;
        this.areaM2 = areaM2;
        this.habitaciones = habitaciones;
        this.propietarioNombre = propietarioNombre;
        this.tipoAcreditacion = tipoAcreditacion;
        this.codigoDocumento = codigoDocumento;
        this.selloVerificacion = selloVerificacion;
        this.perfilFamiliar = perfilFamiliar;
        this.cantidadMaxHijos = cantidadMaxHijos;
        this.aceptaMascotas = aceptaMascotas;
        this.especiePermitida = especiePermitida;
        this.cantidadMaxMascotas = cantidadMaxMascotas;
        this.reglaAreasComunes = reglaAreasComunes;
        this.promedioResenas = promedioResenas;
        this.imagenUrl = imagenUrl;
        this.latitud = latitud;
        this.longitud = longitud;
    }

    public Long getIdInmueble() { return idInmueble; }
    public void setIdInmueble(Long idInmueble) { this.idInmueble = idInmueble; }

    public String getTitulo() { return titulo; }
    public void setTitulo(String titulo) { this.titulo = titulo; }

    public String getTipoOperacion() { return tipoOperacion; }
    public void setTipoOperacion(String tipoOperacion) { this.tipoOperacion = tipoOperacion; }

    public String getZonaSjl() { return zonaSjl; }
    public void setZonaSjl(String zonaSjl) { this.zonaSjl = zonaSjl; }

    public String getDireccionReferencia() { return direccionReferencia; }
    public void setDireccionReferencia(String direccionReferencia) { this.direccionReferencia = direccionReferencia; }

    public Double getPrecioMensualSoles() { return precioMensualSoles; }
    public void setPrecioMensualSoles(Double precioMensualSoles) { this.precioMensualSoles = precioMensualSoles; }

    public Double getGarantiaSoles() { return garantiaSoles; }
    public void setGarantiaSoles(Double garantiaSoles) { this.garantiaSoles = garantiaSoles; }

    public Integer getAreaM2() { return areaM2; }
    public void setAreaM2(Integer areaM2) { this.areaM2 = areaM2; }

    public Integer getHabitaciones() { return habitaciones; }
    public void setHabitaciones(Integer habitaciones) { this.habitaciones = habitaciones; }

    public String getPropietarioNombre() { return propietarioNombre; }
    public void setPropietarioNombre(String propietarioNombre) { this.propietarioNombre = propietarioNombre; }

    public String getTipoAcreditacion() { return tipoAcreditacion; }
    public void setTipoAcreditacion(String tipoAcreditacion) { this.tipoAcreditacion = tipoAcreditacion; }

    public String getCodigoDocumento() { return codigoDocumento; }
    public void setCodigoDocumento(String codigoDocumento) { this.codigoDocumento = codigoDocumento; }

    public String getSelloVerificacion() { return selloVerificacion; }
    public void setSelloVerificacion(String selloVerificacion) { this.selloVerificacion = selloVerificacion; }

    public String getPerfilFamiliar() { return perfilFamiliar; }
    public void setPerfilFamiliar(String perfilFamiliar) { this.perfilFamiliar = perfilFamiliar; }

    public Integer getCantidadMaxHijos() { return cantidadMaxHijos; }
    public void setCantidadMaxHijos(Integer cantidadMaxHijos) { this.cantidadMaxHijos = cantidadMaxHijos; }

    public Boolean getAceptaMascotas() { return aceptaMascotas; }
    public void setAceptaMascotas(Boolean aceptaMascotas) { this.aceptaMascotas = aceptaMascotas; }

    public String getEspeciePermitida() { return especiePermitida; }
    public void setEspeciePermitida(String especiePermitida) { this.especiePermitida = especiePermitida; }

    public Integer getCantidadMaxMascotas() { return cantidadMaxMascotas; }
    public void setCantidadMaxMascotas(Integer cantidadMaxMascotas) { this.cantidadMaxMascotas = cantidadMaxMascotas; }

    public String getReglaAreasComunes() { return reglaAreasComunes; }
    public void setReglaAreasComunes(String reglaAreasComunes) { this.reglaAreasComunes = reglaAreasComunes; }

    public Double getPromedioResenas() { return promedioResenas; }
    public void setPromedioResenas(Double promedioResenas) { this.promedioResenas = promedioResenas; }

    public String getImagenUrl() { return imagenUrl; }
    public void setImagenUrl(String imagenUrl) { this.imagenUrl = imagenUrl; }

    public Double getLatitud() { return latitud; }
    public void setLatitud(Double latitud) { this.latitud = latitud; }

    public Double getLongitud() { return longitud; }
    public void setLongitud(Double longitud) { this.longitud = longitud; }
}
