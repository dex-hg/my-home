package pe.utp.myhome.seguridad;

import java.io.Serial;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import pe.utp.myhome.cuenta.Usuario;

public final class UsuarioAutenticado implements UserDetails, CredentialsContainer {
    @Serial
    private static final long serialVersionUID = 1L;
    private final Long identificador;
    private final String correo;
    private final String rol;
    private final boolean activo;
    private final long versionAcceso;
    private final boolean dosPasos;
    private final boolean codigoComprobado;
    private final byte[] huellaCredencial;
    private String contrasenaHash;

    public UsuarioAutenticado(Usuario usuario) {
        this(usuario, false);
    }

    public UsuarioAutenticado(Usuario usuario, boolean codigoComprobado) {
        identificador = usuario.getIdUsuario();
        correo = usuario.getCorreo();
        rol = usuario.getRol();
        activo = "ACTIVO".equals(usuario.getEstadoCuenta());
        versionAcceso = usuario.getVersionAcceso();
        dosPasos = usuario.isDosPasos();
        this.codigoComprobado = codigoComprobado;
        contrasenaHash = usuario.getContrasenaHash();
        huellaCredencial = huella(contrasenaHash);
    }

    public Long getIdentificador() { return identificador; }
    public boolean correspondeA(Usuario usuario) {
        return "ACTIVO".equals(usuario.getEstadoCuenta()) && versionAcceso == usuario.getVersionAcceso()
                && dosPasos == usuario.isDosPasos()
                && correo.equals(usuario.getCorreo()) && rol.equals(usuario.getRol()) && huellaCredencial != null
                && MessageDigest.isEqual(huellaCredencial, huella(usuario.getContrasenaHash()));
    }

    boolean sesionVigentePara(Usuario usuario) {
        return correspondeA(usuario) && !usuario.estaVetado(OffsetDateTime.now())
                && (!usuario.isDosPasos() || codigoComprobado);
    }

    private static byte[] huella(String hash) {
        try {
            return MessageDigest.getInstance("SHA-256").digest((hash == null ? "" : hash).getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException excepcion) {
            throw new IllegalStateException("SHA-256 no está disponible.", excepcion);
        }
    }
    @Override public String getUsername() { return correo; }
    @Override public String getPassword() { return contrasenaHash; }
    @Override public boolean isEnabled() { return activo; }
    @Override public boolean isAccountNonExpired() { return true; }
    @Override public boolean isAccountNonLocked() { return activo; }
    @Override public boolean isCredentialsNonExpired() { return activo; }
    @Override public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + rol));
    }
    @Override public void eraseCredentials() { contrasenaHash = null; }
}
