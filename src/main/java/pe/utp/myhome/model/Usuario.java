package pe.utp.myhome.model;

import jakarta.persistence.*;

@Entity
@Table(name = "usuarios")
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_usuario")
    private Long idUsuario;

    @Column(name = "id_rol")
    private Integer idRol;

    @Column(name = "nombre_completo")
    private String nombreCompleto;

    @Column(name = "correo")
    private String correo;

    @Column(name = "password")
    private String password;

    @Column(name = "password_bcrypt")
    private String passwordBcrypt;

    @Column(name = "dni")
    private String dni;

    @Column(name = "telefono")
    private String telefono;

    @Column(name = "rol")
    private String rol;

    @Column(name = "estado_cuenta")
    private String estadoCuenta;

    public Usuario() {
    }

    public Usuario(String nombreCompleto, String correo, String password, String dni, String rol) {
        this.nombreCompleto = nombreCompleto;
        this.correo = correo;
        this.password = password;
        this.dni = dni;
        this.rol = rol;
        sincronizarCamposPostgres();
    }

    @PrePersist
    @PreUpdate
    public void sincronizarCamposPostgres() {
        if (this.rol == null || this.rol.trim().isEmpty()) {
            this.rol = obtenerRolPorId(this.idRol);
        }
        if (this.idRol == null) {
            if ("PROPIETARIO".equalsIgnoreCase(this.rol)) {
                this.idRol = 2;
            } else if ("REPRESENTANTE".equalsIgnoreCase(this.rol)) {
                this.idRol = 3;
            } else if ("ADMIN".equalsIgnoreCase(this.rol)) {
                this.idRol = 4;
            } else {
                this.idRol = 1;
            }
        }
        if (this.password == null || this.password.trim().isEmpty()) {
            this.password = "123456";
        }
        if (this.passwordBcrypt == null || this.passwordBcrypt.trim().isEmpty()) {
            this.passwordBcrypt = "$2a$12$K8y7vR9zPq1mN3xL5bV2eO8wQ4tY6uI0pA2sD4fG6hJ8kL0mN2p";
        }
        if (this.telefono == null || this.telefono.trim().isEmpty()) {
            this.telefono = "987654321";
        }
        if (this.estadoCuenta == null || this.estadoCuenta.trim().isEmpty()) {
            this.estadoCuenta = "ACTIVO";
        }
    }

    private String obtenerRolPorId(Integer id) {
        if (id == null) return "INQUILINO";
        switch (id) {
            case 2: return "PROPIETARIO";
            case 3: return "REPRESENTANTE";
            case 4: return "ADMIN";
            default: return "INQUILINO";
        }
    }

    public Long getIdUsuario() { return idUsuario; }
    public void setIdUsuario(Long idUsuario) { this.idUsuario = idUsuario; }

    public Integer getIdRol() { return idRol; }
    public void setIdRol(Integer idRol) { this.idRol = idRol; }

    public String getNombreCompleto() { return nombreCompleto; }
    public void setNombreCompleto(String nombreCompleto) { this.nombreCompleto = nombreCompleto; }

    public String getCorreo() { return correo; }
    public void setCorreo(String correo) { this.correo = correo; }

    public String getPassword() {
        return (password != null && !password.isEmpty()) ? password : "123456";
    }
    public void setPassword(String password) { this.password = password; }

    public String getPasswordBcrypt() { return passwordBcrypt; }
    public void setPasswordBcrypt(String passwordBcrypt) { this.passwordBcrypt = passwordBcrypt; }

    public String getDni() { return dni; }
    public void setDni(String dni) { this.dni = dni; }

    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }

    public String getRol() {
        if (rol != null && !rol.trim().isEmpty()) {
            return rol;
        }
        return obtenerRolPorId(this.idRol);
    }
    public void setRol(String rol) { this.rol = rol; }

    public String getEstadoCuenta() { return estadoCuenta; }
    public void setEstadoCuenta(String estadoCuenta) { this.estadoCuenta = estadoCuenta; }
}
