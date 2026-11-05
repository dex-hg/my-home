package pe.utp.myhome.resenas;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;

@Entity
@Table(name = "resenas_verificadas")
public class ResenaVerificada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idResena;

    private Long idInmueble;
    private Long idAutor;
    private Boolean visible = true;
    private String tituloInmueble;
    private String nombreAutor;
    private String codigoContratoCerrado;
    private Integer ptsComunicacion;
    private Integer ptsVeracidadFotos;
    private Integer ptsTratoMascotas;
    private Integer ptsInstalaciones;
    private Integer ptsSeguridadRuidoSjl;
    private Integer ptsCumplimiento;
    @Column(precision = 3, scale = 2)
    private BigDecimal promedioSeisCriterios;
    private String comentario;

    public ResenaVerificada() {
    }

    public ResenaVerificada(Long idInmueble, String tituloInmueble, String nombreAutor, String codigoContratoCerrado,
                            Integer ptsComunicacion, Integer ptsVeracidadFotos, Integer ptsTratoMascotas,
                            Integer ptsInstalaciones, Integer ptsSeguridadRuidoSjl, Integer ptsCumplimiento,
                            String comentario) {
        this.idInmueble = idInmueble;
        this.tituloInmueble = tituloInmueble;
        this.nombreAutor = nombreAutor;
        this.codigoContratoCerrado = codigoContratoCerrado;
        this.ptsComunicacion = ptsComunicacion;
        this.ptsVeracidadFotos = ptsVeracidadFotos;
        this.ptsTratoMascotas = ptsTratoMascotas;
        this.ptsInstalaciones = ptsInstalaciones;
        this.ptsSeguridadRuidoSjl = ptsSeguridadRuidoSjl;
        this.ptsCumplimiento = ptsCumplimiento;
        this.promedioSeisCriterios = calcularPromedio();
        this.comentario = comentario;
    }

    public final BigDecimal calcularPromedio() {
        Integer[] notas = {ptsComunicacion, ptsVeracidadFotos, ptsTratoMascotas,
                ptsInstalaciones, ptsSeguridadRuidoSjl, ptsCumplimiento};
        int suma = 0;
        for (Integer nota : notas) {
            if (nota == null || nota < 1 || nota > 5) {
                throw new IllegalArgumentException("Las seis calificaciones deben estar entre uno y cinco.");
            }
            suma += nota;
        }
        return BigDecimal.valueOf(suma).divide(BigDecimal.valueOf(6), 2, RoundingMode.HALF_UP);
    }

    public Long getIdAutor() { return idAutor; }
    public void setIdAutor(Long idAutor) { this.idAutor = idAutor; }
    public Boolean getVisible() { return visible; }
    public void setVisible(Boolean visible) { this.visible = visible; }

    public Long getIdResena() { return idResena; }
    public void setIdResena(Long idResena) { this.idResena = idResena; }

    public Long getIdInmueble() { return idInmueble; }
    public void setIdInmueble(Long idInmueble) { this.idInmueble = idInmueble; }

    public String getTituloInmueble() { return tituloInmueble; }
    public void setTituloInmueble(String tituloInmueble) { this.tituloInmueble = tituloInmueble; }

    public String getNombreAutor() { return nombreAutor; }
    public void setNombreAutor(String nombreAutor) { this.nombreAutor = nombreAutor; }

    public String getCodigoContratoCerrado() { return codigoContratoCerrado; }
    public void setCodigoContratoCerrado(String codigoContratoCerrado) { this.codigoContratoCerrado = codigoContratoCerrado; }

    public Integer getPtsComunicacion() { return ptsComunicacion; }
    public void setPtsComunicacion(Integer ptsComunicacion) { this.ptsComunicacion = ptsComunicacion; }

    public Integer getPtsVeracidadFotos() { return ptsVeracidadFotos; }
    public void setPtsVeracidadFotos(Integer ptsVeracidadFotos) { this.ptsVeracidadFotos = ptsVeracidadFotos; }

    public Integer getPtsTratoMascotas() { return ptsTratoMascotas; }
    public void setPtsTratoMascotas(Integer ptsTratoMascotas) { this.ptsTratoMascotas = ptsTratoMascotas; }

    public Integer getPtsInstalaciones() { return ptsInstalaciones; }
    public void setPtsInstalaciones(Integer ptsInstalaciones) { this.ptsInstalaciones = ptsInstalaciones; }

    public Integer getPtsSeguridadRuidoSjl() { return ptsSeguridadRuidoSjl; }
    public void setPtsSeguridadRuidoSjl(Integer ptsSeguridadRuidoSjl) { this.ptsSeguridadRuidoSjl = ptsSeguridadRuidoSjl; }

    public Integer getPtsCumplimiento() { return ptsCumplimiento; }
    public void setPtsCumplimiento(Integer ptsCumplimiento) { this.ptsCumplimiento = ptsCumplimiento; }

    public BigDecimal getPromedioSeisCriterios() { return promedioSeisCriterios; }
    public void setPromedioSeisCriterios(BigDecimal promedioSeisCriterios) { this.promedioSeisCriterios = promedioSeisCriterios; }

    public String getComentario() { return comentario; }
    public void setComentario(String comentario) { this.comentario = comentario; }
}
