package pe.utp.myhome.compartido;

import jakarta.annotation.PostConstruct;
import java.util.Arrays;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.stereotype.Component;

@Component
@DependsOnDatabaseInitialization
@ConditionalOnProperty(name = "myhome.verificar-esquema", havingValue = "true", matchIfMissing = true)
public class VerificadorEsquema {
    private final DataSource origen;
    private final boolean migracionHabilitada;

    public VerificadorEsquema(DataSource origen, @Value("${spring.flyway.enabled:false}") boolean migracionHabilitada) {
        this.origen = origen;
        this.migracionHabilitada = migracionHabilitada;
    }

    @PostConstruct
    public void verificar() {
        if (migracionHabilitada) { return; }

        var historial = Flyway.configure().dataSource(origen).load().info();
        String pendientes = Arrays.stream(historial.all())
                .filter(migracion -> migracion.getVersion() != null && migracion.getState().isResolved())
                .filter(migracion -> !migracion.getState().isApplied() || migracion.getState().isFailed())
                .map(migracion -> "V" + migracion.getVersion())
                .distinct()
                .collect(Collectors.joining(", "));
        if (!pendientes.isEmpty()) {
            throw new IllegalStateException("Faltan migraciones de Flyway (" + pendientes + "). "
                    + "En desarrollo inicia con el perfil Maven desarrollo. Consulta README.md y db/README.md.");
        }
    }
}
