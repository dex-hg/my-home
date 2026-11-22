package pe.utp.myhome.catalogo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.List;

@Entity
@Table(name = "busquedas_guardadas")
public class BusquedaGuardada {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idBusqueda;
    @Column(nullable = false)
    private Long idCuenta;
    @Column(nullable = false, length = 80)
    private String nombre;
    @Column(nullable = false, length = 2400)
    private String ruta;
    @Column(nullable = false)
    private boolean alertas;
    @Version
    private Long version;

    protected BusquedaGuardada() { }

    BusquedaGuardada(Long cuenta, String nombre, String ruta, boolean alertas) {
        idCuenta = cuenta;
        actualizar(nombre, ruta, alertas);
    }

    void actualizar(String nombre, String ruta, boolean alertas) {
        this.nombre = nombre;
        this.ruta = ruta;
        this.alertas = alertas;
    }

    void cambiarAlertas(boolean alertas) { this.alertas = alertas; }

    public Long getIdBusqueda() { return idBusqueda; }
    public Long getVersion() { return version; }
    public String getNombre() { return nombre; }
    public String getRuta() { return ruta; }
    public boolean isAlertas() { return alertas; }
    public String getRutaEdicion() { return RutasCatalogo.editarBusqueda(ruta, idBusqueda); }
    public List<RutasCatalogo.FiltroActivo> getFiltros() { return RutasCatalogo.filtrosActivos(ruta); }
}
