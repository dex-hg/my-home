package pe.utp.myhome.inmuebles;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Locale;

@Entity
@Table(name = "inmuebles")
public class Inmueble {
    public static final String DISPONIBLE = "DISPONIBLE";
    public static final String ALQUILADO = "ALQUILADO";
    static final String PERFIL_SIN_HIJOS = "Pareja o persona sola";
    static final String PERFIL_FAMILIAR = "Familia con hijos, pareja o persona sola";
    static final String APROBADO = "APROBADO";
    static final String RECHAZADO = "RECHAZADO";
    static final int LONGITUD_MOTIVO_RECHAZO = 500;


    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idInmueble;

    @Column(name = "id_propietario")
    private Long idPropietario;
    private Long idRevisor;
    private OffsetDateTime fechaRevision;
    @Version
    private Long version;

    private String titulo;
    private String tipoOperacion;
    private String zonaSjl;
    private String direccionReferencia;
    @Column(precision = 10, scale = 2)
    private BigDecimal precioMensualSoles;
    @Column(precision = 10, scale = 2)
    private BigDecimal garantiaSoles;

    @Column(name = "area_m2")
    private Integer areaM2;

    private Integer habitaciones;
    @Embedded
    private FichaVivienda fichaVivienda;
    private String propietarioNombre;
    private String tipoAcreditacion;
    private String codigoDocumento;
    private String selloVerificacion;
    @Column(name = "estado_disponibilidad", nullable = false, length = 20)
    private String estadoDisponibilidad = DISPONIBLE;
    private OffsetDateTime pausadoEn;
    private OffsetDateTime disponibilidadConfirmadaEn;
    @Column(length = LONGITUD_MOTIVO_RECHAZO)
    private String motivoRechazo;
    private String perfilFamiliar;
    private Integer cantidadMaxHijos;
    private Boolean aceptaMascotas;
    private String especiePermitida;
    private Integer cantidadMaxMascotas;
    private String reglaAreasComunes;
    @Column(precision = 3, scale = 2)
    private BigDecimal promedioResenas;
    @Column(length = 2048)
    private String imagenUrl;
    private Double latitud;
    private Double longitud;
    @Column(name = "ubicacion_confirmada", nullable = false)
    private boolean ubicacionConfirmada;
    private Double latitudReferencia;
    private Double longitudReferencia;
    @Column(nullable = false)
    private boolean correccionUbicacionPendiente;
    private Long idSustentoActual;
    private Long idFotoPortada;
    @Column(nullable = false)
    private int revisionArchivos;
    @Column(nullable = false)
    private int revisionCotejo;

    public Long getIdSustentoActual() { return idSustentoActual; }
    public void setIdSustentoActual(Long identificador) { idSustentoActual = identificador; }
    public Long getIdFotoPortada() { return idFotoPortada; }
    public void setIdFotoPortada(Long identificador) { idFotoPortada = identificador; }
    public void registrarCambioArchivos() { revisionArchivos++; }
    public int getRevisionArchivos() { return revisionArchivos; }
    public int getRevisionCotejo() { return revisionCotejo; }
    public int nuevaEdicionCotejo() { return ++revisionCotejo; }
    public Double getLatitudReferencia() { return latitudReferencia; }
    public Double getLongitudReferencia() { return longitudReferencia; }
    public boolean isCorreccionUbicacionPendiente() { return correccionUbicacionPendiente; }

    void fijarReferencia() {
        if (latitudReferencia == null && ubicacionConfirmada) {
            latitudReferencia = latitud;
            longitudReferencia = longitud;
        }
    }

    void corregirUbicacion(String direccion, Double latitud, Double longitud) {
        direccionReferencia = direccion;
        this.latitud = latitud;
        this.longitud = longitud;
        ubicacionConfirmada = true;
        correccionUbicacionPendiente = true;
    }

    void finalizarCorreccionUbicacion() { correccionUbicacionPendiente = false; }

    public void enviarARevision() {
        selloVerificacion = "PENDIENTE DE VALIDACIÓN";
        motivoRechazo = null;
        idRevisor = null;
        fechaRevision = null;
    }

    public int capacidadHijos() {
        String perfil = perfilFamiliar == null ? "" : perfilFamiliar.strip();
        if (cantidadMaxHijos == null || PERFIL_SIN_HIJOS.equalsIgnoreCase(perfil)) { return 0; }
        return Math.clamp(cantidadMaxHijos, 0, 8);
    }

    public int capacidadMascotas() {
        return cantidadMaxMascotas == null ? 0 : Math.clamp(cantidadMaxMascotas, 0, 5);
    }

    public String perfilVisible() {
        if (perfilFamiliar == null) { return ""; }
        return capacidadHijos() == 0 && perfilFamiliar.toLowerCase(Locale.ROOT).contains("familia con hijos")
                ? PERFIL_SIN_HIJOS : perfilFamiliar;
    }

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
        this.precioMensualSoles = precioMensualSoles == null ? null : BigDecimal.valueOf(precioMensualSoles);
        this.garantiaSoles = garantiaSoles == null ? null : BigDecimal.valueOf(garantiaSoles);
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
        this.promedioResenas = promedioResenas == null ? null : BigDecimal.valueOf(promedioResenas);
        this.imagenUrl = imagenUrl;
        this.latitud = latitud;
        this.longitud = longitud;
    }

    public Long getIdPropietario() { return idPropietario; }
    public void setIdPropietario(Long idPropietario) { this.idPropietario = idPropietario; }
    public Long getIdRevisor() { return idRevisor; }
    public void setIdRevisor(Long idRevisor) { this.idRevisor = idRevisor; }
    public OffsetDateTime getFechaRevision() { return fechaRevision; }
    public void setFechaRevision(OffsetDateTime fechaRevision) { this.fechaRevision = fechaRevision; }
    public Long getVersion() { return version; }
    public String getEstadoDisponibilidad() { return estadoDisponibilidad; }
    public boolean estaDisponible() { return DISPONIBLE.equals(estadoDisponibilidad); }
    public boolean isPausado() { return pausadoEn != null; }
    public OffsetDateTime getDisponibilidadConfirmadaEn() { return disponibilidadConfirmadaEn; }
    void pausar(OffsetDateTime ahora) { pausadoEn = ahora; }
    void confirmarDisponibilidad(OffsetDateTime ahora) { disponibilidadConfirmadaEn = ahora; }
    void reactivar(OffsetDateTime ahora) {
        pausadoEn = null;
        confirmarDisponibilidad(ahora);
    }
    public void marcarAlquilado() {
        estadoDisponibilidad = ALQUILADO;
        pausadoEn = null;
    }
    public void liberarEnPausa(OffsetDateTime ahora) {
        estadoDisponibilidad = DISPONIBLE;
        pausar(ahora);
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

    public BigDecimal getPrecioMensualSoles() { return precioMensualSoles; }
    public void setPrecioMensualSoles(BigDecimal precioMensualSoles) { this.precioMensualSoles = precioMensualSoles; }

    public BigDecimal getGarantiaSoles() { return garantiaSoles; }
    public void setGarantiaSoles(BigDecimal garantiaSoles) { this.garantiaSoles = garantiaSoles; }

    public Integer getAreaM2() { return areaM2; }
    public void setAreaM2(Integer areaM2) { this.areaM2 = areaM2; }

    public Integer getHabitaciones() { return habitaciones; }
    public void setHabitaciones(Integer habitaciones) { this.habitaciones = habitaciones; }

    public FichaVivienda getFichaVivienda() { return fichaVivienda; }
    void actualizarFicha(FichaVivienda ficha) { fichaVivienda = ficha; }

    public TipoVivienda tipoVivienda() { return fichaVivienda == null ? null : fichaVivienda.tipoVivienda(); }

    public String getPropietarioNombre() { return propietarioNombre; }
    public void setPropietarioNombre(String propietarioNombre) { this.propietarioNombre = propietarioNombre; }

    public String getTipoAcreditacion() { return tipoAcreditacion; }
    public void setTipoAcreditacion(String tipoAcreditacion) { this.tipoAcreditacion = tipoAcreditacion; }

    public String getCodigoDocumento() { return codigoDocumento; }
    public void setCodigoDocumento(String codigoDocumento) { this.codigoDocumento = codigoDocumento; }

    public String getSelloVerificacion() { return selloVerificacion; }
    public void setSelloVerificacion(String selloVerificacion) { this.selloVerificacion = selloVerificacion; }

    public String getMotivoRechazo() { return motivoRechazo; }
    public void setMotivoRechazo(String motivoRechazo) { this.motivoRechazo = motivoRechazo; }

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

    public BigDecimal getPromedioResenas() { return promedioResenas; }
    public void setPromedioResenas(BigDecimal promedioResenas) { this.promedioResenas = promedioResenas; }

    public String getImagenUrl() { return imagenUrl; }
    public void setImagenUrl(String imagenUrl) { this.imagenUrl = imagenUrl; }

    public Double getLatitud() { return latitud; }
    public void setLatitud(Double latitud) { this.latitud = latitud; }

    public Double getLongitud() { return longitud; }
    public void setLongitud(Double longitud) { this.longitud = longitud; }
    public boolean isUbicacionConfirmada() { return ubicacionConfirmada; }
    public void setUbicacionConfirmada(boolean ubicacionConfirmada) { this.ubicacionConfirmada = ubicacionConfirmada; }
}
