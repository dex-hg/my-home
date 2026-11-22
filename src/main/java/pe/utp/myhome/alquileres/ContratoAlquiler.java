package pe.utp.myhome.alquileres;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import pe.utp.myhome.archivos.ArchivosPreparados;

@Entity
@Table(name = "contratos_alquiler")
class ContratoAlquiler {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idContrato;
    @Column(nullable = false)
    private Long idAlquiler;
    @Column(nullable = false)
    private Long adjuntadoPor;
    @Column(nullable = false, length = 140)
    private String nombre;
    @Column(nullable = false)
    private OffsetDateTime fechaCarga;
    @Column(nullable = false)
    private int numeroVersion;
    @Column(nullable = false, length = 64)
    private String huella;
    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] contenido;

    protected ContratoAlquiler() { }

    ContratoAlquiler(Long alquiler, Long cuenta, ArchivosPreparados.Sustento pdf, int version, String huella, OffsetDateTime ahora) {
        idAlquiler = alquiler;
        adjuntadoPor = cuenta;
        nombre = pdf.nombre();
        fechaCarga = ahora;
        numeroVersion = version;
        this.huella = huella;
        contenido = pdf.contenido();
    }

    String nombre() { return nombre; }
    byte[] contenido() { return contenido; }

    interface Resumen {
        Long getIdContrato();
        Long getAdjuntadoPor();
        String getNombre();
        OffsetDateTime getFechaCarga();
        int getNumeroVersion();
    }
}
