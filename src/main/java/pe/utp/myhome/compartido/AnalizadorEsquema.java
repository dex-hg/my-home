package pe.utp.myhome.compartido;

import org.hibernate.tool.schema.spi.SchemaManagementException;
import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

public class AnalizadorEsquema extends AbstractFailureAnalyzer<SchemaManagementException> {
    @Override
    protected FailureAnalysis analyze(Throwable fallo, SchemaManagementException causa) {
        return new FailureAnalysis(
                "El esquema de la base configurada no coincide con el de My Home. " + causa.getMessage(),
                "Comprueba la base indicada en la URL JDBC y sigue el procedimiento correspondiente en db/README.md.",
                causa);
    }
}
