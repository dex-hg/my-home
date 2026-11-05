package pe.utp.myhome.resenas;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "acreditaciones_resena")
public class AcreditacionResena {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idAcreditacion;
    private Long idInmueble;
    private Long idInquilino;
    private Long idAdministrador;
    @Column(length = 40)
    private String codigoContrato;
    @Column(length = 500)
    private String observacion;
    private OffsetDateTime fechaAcreditacion;

    public Long getIdAcreditacion() { return idAcreditacion; }
    public Long getIdInmueble() { return idInmueble; }
    public void setIdInmueble(Long idInmueble) { this.idInmueble = idInmueble; }
    public Long getIdInquilino() { return idInquilino; }
    public void setIdInquilino(Long idInquilino) { this.idInquilino = idInquilino; }
    public Long getIdAdministrador() { return idAdministrador; }
    public void setIdAdministrador(Long idAdministrador) { this.idAdministrador = idAdministrador; }
    public String getCodigoContrato() { return codigoContrato; }
    public void setCodigoContrato(String codigoContrato) { this.codigoContrato = codigoContrato; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
    public OffsetDateTime getFechaAcreditacion() { return fechaAcreditacion; }
    public void setFechaAcreditacion(OffsetDateTime fechaAcreditacion) { this.fechaAcreditacion = fechaAcreditacion; }
}
