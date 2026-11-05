package pe.utp.myhome.cuenta;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

@Entity
@Table(name = "usuarios")
public class Usuario {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_usuario")
    private Long idUsuario;
    @Column(name = "id_rol", nullable = false)
    private Integer idRol;
    @Column(name = "nombre_completo", length = 150, nullable = false)
    private String nombreCompleto;
    @Column(nullable = false, length = 120)
    private String correo;
    @JsonIgnore
    @Column(name = "password_bcrypt", nullable = false, length = 255)
    private String contrasenaHash;
    @Column(nullable = false, length = 8)
    private String dni;
    @Column(nullable = false, length = 15)
    private String telefono = "";
    @Column(nullable = false, length = 40)
    private String rol;
    @Column(name = "estado_cuenta", nullable = false, length = 40)
    private String estadoCuenta = "ACTIVO";

    public Long getIdUsuario() { return idUsuario; }
    public void setIdUsuario(Long idUsuario) { this.idUsuario = idUsuario; }
    public Integer getIdRol() { return idRol; }
    public void setIdRol(Integer idRol) { this.idRol = idRol; }
    public String getNombreCompleto() { return nombreCompleto; }
    public void setNombreCompleto(String nombreCompleto) { this.nombreCompleto = nombreCompleto; }
    public String getCorreo() { return correo; }
    public void setCorreo(String correo) { this.correo = correo; }
    public String getContrasenaHash() { return contrasenaHash; }
    public void setContrasenaHash(String contrasenaHash) { this.contrasenaHash = contrasenaHash; }
    public String getDni() { return dni; }
    public void setDni(String dni) { this.dni = dni; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public String getRol() { return rol; }
    public void setRol(String rol) { this.rol = rol; }
    public String getEstadoCuenta() { return estadoCuenta; }
    public void setEstadoCuenta(String estadoCuenta) { this.estadoCuenta = estadoCuenta; }
}
