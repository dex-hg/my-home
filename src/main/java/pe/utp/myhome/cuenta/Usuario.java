package pe.utp.myhome.cuenta;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.OffsetDateTime;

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
    private OffsetDateTime correoVerificadoEn;
    @Column(nullable = false)
    private boolean dosPasos;
    @Column(nullable = false)
    private long versionAcceso;
    @Column(nullable = false)
    private int avisosCorreo;
    @Column(nullable = false)
    private boolean administradorPrincipal;
    @Column(length = 40)
    private String rolAnterior;
    private OffsetDateTime vetadoHasta;

    public Long getIdUsuario() { return idUsuario; }
    public void setIdUsuario(Long idUsuario) { this.idUsuario = idUsuario; }
    public Integer getIdRol() { return idRol; }
    public void setIdRol(Integer idRol) { this.idRol = idRol; }
    public String getNombreCompleto() { return nombreCompleto; }
    public void setNombreCompleto(String nombreCompleto) { this.nombreCompleto = nombreCompleto; }
    public String getCorreo() { return correo; }
    public void setCorreo(String correo) {
        if (this.correo != null && !this.correo.equals(correo)) {
            if (dosPasos) { throw new IllegalStateException("El cambio de correo requiere verificar la nueva dirección."); }
            correoVerificadoEn = null;
            renovarAcceso();
        }
        this.correo = correo;
    }

    void cambiarCorreoVerificado(String correo, OffsetDateTime fecha) {
        this.correo = correo;
        verificarCorreo(fecha);
        renovarAcceso();
    }
    public String getContrasenaHash() { return contrasenaHash; }
    public void setContrasenaHash(String contrasenaHash) { this.contrasenaHash = contrasenaHash; }
    void actualizarContrasena(String codificada) {
        contrasenaHash = codificada;
        renovarAcceso();
    }
    public String getDni() { return dni; }
    public void setDni(String dni) { this.dni = dni; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public String getRol() { return rol; }
    public void setRol(String rol) { this.rol = rol; }
    public String getEstadoCuenta() { return estadoCuenta; }
    public void setEstadoCuenta(String estadoCuenta) { this.estadoCuenta = estadoCuenta; }
    public boolean isCorreoVerificado() { return correoVerificadoEn != null; }
    public void verificarCorreo(OffsetDateTime fecha) { correoVerificadoEn = fecha; }
    public boolean isDosPasos() { return dosPasos; }
    void configurarDosPasos(boolean activo) {
        dosPasos = activo;
        renovarAcceso();
    }
    @JsonIgnore public long getVersionAcceso() { return versionAcceso; }
    public void renovarAcceso() { versionAcceso++; }
    @JsonIgnore public int getAvisosCorreo() { return avisosCorreo; }
    public void configurarAvisosCorreo(int preferencias) { avisosCorreo = preferencias; }
    @JsonIgnore public boolean isAdministradorPrincipal() { return administradorPrincipal; }
    @JsonIgnore public String getRolAnterior() { return rolAnterior; }
    @JsonIgnore public OffsetDateTime getVetadoHasta() { return vetadoHasta; }
    public boolean estaVetado(OffsetDateTime ahora) { return vetadoHasta != null && vetadoHasta.isAfter(ahora); }
    public boolean accesoDisponible(OffsetDateTime ahora) { return "ACTIVO".equals(estadoCuenta) && !estaVetado(ahora); }

    void designarPrincipal() {
        administradorPrincipal = true;
        vetadoHasta = null;
        renovarAcceso();
    }

    void concederAdministracion(int identificador) {
        rolAnterior = rol;
        rol = "ADMIN";
        idRol = identificador;
        renovarAcceso();
    }

    void retirarAdministracion(String ordinario, int identificador) {
        rol = ordinario;
        idRol = identificador;
        rolAnterior = null;
        renovarAcceso();
    }

    void vetarHasta(OffsetDateTime fecha) {
        vetadoHasta = fecha;
        renovarAcceso();
    }

    void levantarVeto() {
        vetadoHasta = null;
        renovarAcceso();
    }
}
