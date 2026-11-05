package pe.utp.myhome.cuenta;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RepositorioRoles {
    private final JdbcTemplate consultas;

    public RepositorioRoles(JdbcTemplate consultas) { this.consultas = consultas; }

    public Integer buscarIdentificador(String nombre) {
        return consultas.queryForObject("SELECT id_rol FROM roles WHERE nombre_rol = ?", Integer.class, nombre);
    }
}
