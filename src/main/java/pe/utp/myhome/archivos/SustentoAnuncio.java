package pe.utp.myhome.archivos;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Entity
@Table(name = "sustentos_inmueble")
public class SustentoAnuncio {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idSustento;
    @Column(nullable = false)
    private Long idInmueble;
    @Column(nullable = false)
    private int numeroVersion;
    @Column(nullable = false, length = 140)
    private String nombre;
    @Column(nullable = false)
    private OffsetDateTime fechaCarga;
    @Column(nullable = false, length = ArchivosPreparados.MAXIMO_BYTES)
    private byte[] contenido;

    protected SustentoAnuncio() { }

    SustentoAnuncio(Long idInmueble, int numeroVersion, ArchivosPreparados.Sustento archivo, OffsetDateTime fecha) {
        this.idInmueble = idInmueble;
        this.numeroVersion = numeroVersion;
        nombre = archivo.nombre();
        contenido = archivo.contenido();
        fechaCarga = fecha;
    }

    Long id() { return idSustento; }
    String nombre() { return nombre; }
    byte[] contenido() { return contenido; }

    public interface Resumen {
        DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm", Locale.forLanguageTag("es-PE"))
                .withZone(ZoneId.of("America/Lima"));
        Long getIdSustento();
        String getNombre();
        int getNumeroVersion();
        OffsetDateTime getFechaCarga();
        default String getFechaVisible() { return FECHA.format(getFechaCarga()); }
    }
}
