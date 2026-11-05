package db.migration;

import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** Conversión explícita de credenciales; no se ejecuta en cada arranque. */
public class V2__SanearCredenciales extends BaseJavaMigration {
    @Override
    public Integer getChecksum() { return 2026110401; }

    @Override
    public void migrate(Context contexto) throws Exception {
        BCryptPasswordEncoder codificador = new BCryptPasswordEncoder(12);
        Set<String> repetidos = new HashSet<>();
        try (var consulta = contexto.getConnection().createStatement();
             var filas = consulta.executeQuery("SELECT password_bcrypt FROM usuarios WHERE password_bcrypt IS NOT NULL GROUP BY password_bcrypt HAVING count(*) > 1")) {
            while (filas.next()) { repetidos.add(filas.getString(1)); }
        }
        try (var consulta = contexto.getConnection().createStatement();
             var filas = consulta.executeQuery("SELECT id_usuario, password, password_bcrypt, rol, estado_cuenta FROM usuarios");
             PreparedStatement actualizacion = contexto.getConnection().prepareStatement(
                     "UPDATE usuarios SET password = NULL, password_bcrypt = ?, estado_cuenta = ? WHERE id_usuario = ?")) {
            while (filas.next()) {
                String anterior = filas.getString("password");
                String hash = filas.getString("password_bcrypt");
                String estado = filas.getString("estado_cuenta");
                boolean restablecer = "ADMIN".equals(filas.getString("rol"));
                if (anterior != null && !anterior.isBlank() && anterior.getBytes(StandardCharsets.UTF_8).length <= 72) {
                    hash = codificador.encode(anterior);
                    restablecer |= anterior.length() < 8;
                } else if (hash == null || !hash.matches("\\$2[aby]\\$(0[4-9]|1[0-6])\\$[./A-Za-z0-9]{53}") || repetidos.contains(hash)
                        || anterior != null && !anterior.isBlank()) {
                    hash = codificador.encode(UUID.randomUUID().toString());
                    restablecer = true;
                }
                if (restablecer && "ACTIVO".equals(estado)) { estado = "REQUIERE_RESTABLECIMIENTO"; }
                actualizacion.setString(1, hash);
                actualizacion.setString(2, estado);
                actualizacion.setLong(3, filas.getLong("id_usuario"));
                actualizacion.addBatch();
            }
            actualizacion.executeBatch();
        }
    }
}
