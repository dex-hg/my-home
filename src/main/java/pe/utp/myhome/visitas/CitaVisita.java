package pe.utp.myhome.visitas;

import jakarta.persistence.*;

@Entity
@Table(name = "citas_visita")
public class CitaVisita {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idCita;

    private Long idInmueble;
    private Long idInquilino;
    private Long idCancelador;
    private java.time.OffsetDateTime fechaCancelacion;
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
    public void setIdCancelador(Long idCancelador) { this.idCancelador = idCancelador; }
    public java.time.OffsetDateTime getFechaCancelacion() { return fechaCancelacion; }
    public void setFechaCancelacion(java.time.OffsetDateTime fechaCancelacion) { this.fechaCancelacion = fechaCancelacion; }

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

    public String getEstadoCita() { return estadoCita; }
    public void setEstadoCita(String estadoCita) { this.estadoCita = estadoCita; }
}
