package pe.utp.myhome.cuenta;

import org.springframework.web.bind.annotation.BindParam;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** El contrato HTML conserva "password"; el dominio utiliza "contrasena". */
public record DatosRegistro(@NotBlank @Size(min = 3, max = 150) String nombreCompleto,
                            @NotBlank @Email @Size(max = 120) String correo,
                            @BindParam("password") @NotBlank @Size(min = 8) String contrasena,
                            @NotBlank @Pattern(regexp = "[0-9]{8}") String dni,
                            @NotBlank @Pattern(regexp = "INQUILINO|PROPIETARIO") String rol) {
    public DatosRegistro {
        nombreCompleto = nombreCompleto == null ? null : nombreCompleto.strip();
        correo = correo == null ? null : correo.strip();
    }
    @Override public String toString() { return "DatosRegistro[contenido protegido]"; }
}
