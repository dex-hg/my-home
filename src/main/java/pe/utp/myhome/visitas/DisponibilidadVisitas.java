package pe.utp.myhome.visitas;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "disponibilidad_visitas")
class DisponibilidadVisitas {
    @Id
    private Long idInmueble;
    @Version
    private Long version;
    private boolean horarioPropio;

    @ElementCollection
    @CollectionTable(name = "franjas_visita", joinColumns = @JoinColumn(name = "id_inmueble"))
    private List<FranjaVisita> franjas = new ArrayList<>();

    protected DisponibilidadVisitas() { }

    DisponibilidadVisitas(Long idInmueble) { this.idInmueble = idInmueble; }

    long version() { return version == null ? -1L : version; }
    boolean horarioPropio() { return horarioPropio; }
    List<FranjaVisita> franjas() { return franjas; }

    void guardarSemana(boolean propia, List<FranjaVisita> nuevas) {
        horarioPropio = propia;
        franjas.removeIf(franja -> franja.fecha() == null);
        franjas.addAll(nuevas);
    }

    void guardarExcepcion(LocalDate fecha, List<FranjaVisita> nuevas) {
        franjas.removeIf(franja -> fecha.equals(franja.fecha()));
        franjas.addAll(nuevas);
    }
}
