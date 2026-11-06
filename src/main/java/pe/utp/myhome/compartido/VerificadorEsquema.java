package pe.utp.myhome.compartido;

import jakarta.annotation.PostConstruct;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.jdbc.BadSqlGrammarException;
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
        Integer aplicadas;
        try {
            aplicadas = consultas.queryForObject(
                    "SELECT count(*) FROM flyway_schema_history WHERE version IN ('1', '2', '3') AND success = TRUE", Integer.class);
        } catch (BadSqlGrammarException excepcion) {
            if ("42P01".equals(excepcion.getSQLException().getSQLState())) {
                throw new IllegalStateException(
                        "Falta el historial de Flyway. Sigue la preparación de una base nueva o heredada en db/README.md.", excepcion);
            }
            throw excepcion;
        }
        if (aplicadas == null || aplicadas != 3) {
            throw new IllegalStateException("Faltan migraciones de Flyway hasta V3. Consulta el procedimiento en db/README.md.");
        }
    }
}
