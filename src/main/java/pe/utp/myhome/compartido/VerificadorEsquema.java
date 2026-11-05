package pe.utp.myhome.compartido;

import jakarta.annotation.PostConstruct;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@DependsOnDatabaseInitialization
@ConditionalOnProperty(name = "myhome.verificar-esquema", havingValue = "true", matchIfMissing = true)
public class VerificadorEsquema {
    private final JdbcTemplate consultas;

    public VerificadorEsquema(JdbcTemplate consultas) { this.consultas = consultas; }

    @PostConstruct
    public void verificar() {
        try {
            Integer aplicadas = consultas.queryForObject(
                    "SELECT count(*) FROM flyway_schema_history WHERE version IN ('1', '2') AND success = TRUE", Integer.class);
            if (aplicadas == null || aplicadas != 2) {
                throw new IllegalStateException("Primero deben aplicarse las migraciones de estructura y credenciales.");
            }
        } catch (org.springframework.dao.DataAccessException excepcion) {
            throw new IllegalStateException("No se encontró un esquema migrado. Consulta el procedimiento de instalación.", excepcion);
        }
    }
}
