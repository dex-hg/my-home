package pe.utp.myhome.visitas;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "citas_visita")
public class CitaVisita {
    public static final String CONFIRMADA = "CONFIRMADA";
    public static final String CANCELADA = "CANCELADA";
    public static final String INMUEBLE_ALQUILADO = "INMUEBLE_ALQUILADO";
    static final String INMUEBLE_RECHAZADO = "INMUEBLE_RECHAZADO";
    static final String VETO_CUENTA = "VETO_CUENTA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idCita;

    private Long idInmueble;
    private Long idInquilino;
    private Long idCancelador;
    private Long idVeto;
    private OffsetDateTime fechaCancelacion;
    @Column(length = 40)
    private String motivoCancelacion;
    @Version
    private Long version;
    private String tituloInmueble;
    private String direccionInmueble;
    private String nombreInquilino;
    private String dniInquilino;
    private String telefonoInquilino;
    private String correoInquilino;
    private String detalleMascotaInquilino;
    private String fechaHoraVisita;
    private OffsetDateTime inicioVisita;
    private String estadoCita;

    public CitaVisita() {
    }

    public CitaVisita(Long idInmueble, String tituloInmueble, String direccionInmueble,
                      String nombreInquilino, String dniInquilino,
                      String telefonoInquilino, String correoInquilino,
                      String detalleMascotaInquilino, String fechaHoraVisita, String estadoCita) {
        this.idInmueble = idInmueble;
        this.tituloInmueble = tituloInmueble;
        this.direccionInmueble = direccionInmueble;
        this.nombreInquilino = nombreInquilino;
        this.dniInquilino = dniInquilino;
        this.telefonoInquilino = telefonoInquilino;
        this.correoInquilino = correoInquilino;
        this.detalleMascotaInquilino = detalleMascotaInquilino;
        this.fechaHoraVisita = fechaHoraVisita;
        this.estadoCita = estadoCita;
    }

    public Long getIdInquilino() { return idInquilino; }
    public void setIdInquilino(Long idInquilino) { this.idInquilino = idInquilino; }

    public Long getIdCancelador() { return idCancelador; }
    public Long getIdVeto() { return idVeto; }
    public void setIdCancelador(Long idCancelador) { this.idCancelador = idCancelador; }
    public OffsetDateTime getFechaCancelacion() { return fechaCancelacion; }
    public String getMotivoCancelacion() { return motivoCancelacion; }

    public Long getIdCita() { return idCita; }
    public void setIdCita(Long idCita) { this.idCita = idCita; }

    public Long getIdInmueble() { return idInmueble; }
    public void setIdInmueble(Long idInmueble) { this.idInmueble = idInmueble; }

    public String getTituloInmueble() { return tituloInmueble; }
    public void setTituloInmueble(String tituloInmueble) { this.tituloInmueble = tituloInmueble; }

    public String getDireccionInmueble() { return direccionInmueble; }
    public void setDireccionInmueble(String direccionInmueble) { this.direccionInmueble = direccionInmueble; }

    public String getNombreInquilino() { return nombreInquilino; }
    public void setNombreInquilino(String nombreInquilino) { this.nombreInquilino = nombreInquilino; }

    public String getDniInquilino() { return dniInquilino; }
    public void setDniInquilino(String dniInquilino) { this.dniInquilino = dniInquilino; }

    public String getTelefonoInquilino() { return telefonoInquilino; }
    public void setTelefonoInquilino(String telefonoInquilino) { this.telefonoInquilino = telefonoInquilino; }

    public String getCorreoInquilino() { return correoInquilino; }
    public void setCorreoInquilino(String correoInquilino) { this.correoInquilino = correoInquilino; }

    public String getDetalleMascotaInquilino() { return detalleMascotaInquilino; }
    public void setDetalleMascotaInquilino(String detalleMascotaInquilino) { this.detalleMascotaInquilino = detalleMascotaInquilino; }

    public String getFechaHoraVisita() { return fechaHoraVisita; }
    public void setFechaHoraVisita(String fechaHoraVisita) { this.fechaHoraVisita = fechaHoraVisita; }

    public OffsetDateTime getInicioVisita() { return inicioVisita; }
    public void setInicioVisita(OffsetDateTime inicioVisita) { this.inicioVisita = inicioVisita; }

    public String getEstadoCita() { return estadoCita; }
    public void setEstadoCita(String estadoCita) { this.estadoCita = estadoCita; }

    public boolean estaActiva(OffsetDateTime ahora) {
        return CONFIRMADA.equals(estadoCita) && inicioVisita != null && inicioVisita.isAfter(ahora);
    }

    public boolean tieneVisitanteConfirmado() {
        return CONFIRMADA.equals(estadoCita) && idInquilino != null;
    }

    public boolean permiteProponer(OffsetDateTime ahora) {
        return tieneVisitanteConfirmado() && inicioVisita != null && !inicioVisita.isAfter(ahora);
    }

    public String getHorarioVisible() {
        if (inicioVisita != null) { return CalendarioVisitas.etiqueta(inicioVisita); }
        return fechaHoraVisita == null || fechaHoraVisita.isBlank()
                ? "Sin fecha registrada" : fechaHoraVisita + " (sin fecha registrada)";
    }

    public String estadoVisible(OffsetDateTime ahora) {
        if (CANCELADA.equals(estadoCita)) {
            if (INMUEBLE_ALQUILADO.equals(motivoCancelacion)) { return "Cancelada por alquiler confirmado"; }
            if (VETO_CUENTA.equals(motivoCancelacion)) { return "Cancelada por veto de cuenta"; }
            return INMUEBLE_RECHAZADO.equals(motivoCancelacion) ? "Cancelada por retiro del anuncio" : "Cancelada";
        }
        if (inicioVisita == null) { return "Histórica"; }
        return estaActiva(ahora) ? "Confirmada" : "Horario transcurrido";
    }

    void cancelar(Long identificadorActor, OffsetDateTime fecha, String motivo) {
        estadoCita = CANCELADA;
        idCancelador = identificadorActor;
        fechaCancelacion = fecha;
        motivoCancelacion = motivo;
    }

    void cancelarPorVeto(Long veto, Long responsable, OffsetDateTime ahora) {
        cancelar(responsable, ahora, VETO_CUENTA);
        idVeto = veto;
    }
}
