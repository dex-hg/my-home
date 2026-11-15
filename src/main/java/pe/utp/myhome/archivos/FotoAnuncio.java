package pe.utp.myhome.archivos;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "fotos_inmueble")
public class FotoAnuncio {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idFoto;
    @Column(nullable = false)
    private Long idInmueble;
    @Column(nullable = false, length = 140)
    private String nombre;
    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] contenido;
    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] miniatura;
    @Column(nullable = false)
    private boolean publicada;

    protected FotoAnuncio() { }

    FotoAnuncio(Long idInmueble, ArchivosPreparados.Foto foto) {
        this.idInmueble = idInmueble;
        nombre = foto.nombre();
        contenido = foto.contenido();
        miniatura = foto.miniatura();
    }

    Long id() { return idFoto; }

    public interface Resumen {
        Long getIdFoto();
        String getNombre();
    }
}
