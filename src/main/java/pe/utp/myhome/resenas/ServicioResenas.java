package pe.utp.myhome.resenas;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.cuenta.RepositorioUsuarios;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.RepositorioInmuebles;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.seguridad.ServicioSesion;

@Service
public class ServicioResenas {
    private final RepositorioResenas resenas;
    private final RepositorioInmuebles inmuebles;
    private final RepositorioUsuarios usuarios;
    private final RepositorioAcreditaciones acreditaciones;
    private final ServicioSesion sesiones;

    public ServicioResenas(RepositorioResenas resenas, RepositorioInmuebles inmuebles, RepositorioUsuarios usuarios,
                          RepositorioAcreditaciones acreditaciones, ServicioSesion sesiones) {
        this.resenas = resenas;
        this.inmuebles = inmuebles;
        this.usuarios = usuarios;
        this.acreditaciones = acreditaciones;
        this.sesiones = sesiones;
    }

    @Transactional
    public ResenaVerificada publicar(DatosResena datos) {
        var autor = sesiones.exigirUsuario();
        Validaciones.identificador(datos.idInmueble());
        String codigo = Validaciones.texto(datos.codigoContratoCerrado(), 4, 40, "código de contrato");
        String comentario = Validaciones.texto(datos.comentario(), 10, 300, "comentario");
        Integer[] notas = {datos.ptsComunicacion(), datos.ptsVeracidadFotos(), datos.ptsTratoMascotas(),
                datos.ptsInstalaciones(), datos.ptsSeguridadRuidoSjl(), datos.ptsCumplimiento()};
        for (Integer nota : notas) { Validaciones.numero(nota, 1, 5, "calificación"); }
        Inmueble inmueble = inmuebles.buscarBloqueado(datos.idInmueble()).orElseThrow(ExcepcionOperacion::noEncontrado);
        if (!inmuebles.estaPublicado(inmueble.getIdInmueble())) { throw ExcepcionOperacion.conflicto("El inmueble no está publicado."); }
        if (autor.getIdUsuario().equals(inmueble.getIdPropietario())
                || !acreditaciones.existe(inmueble.getIdInmueble(), autor.getIdUsuario(), codigo)) {
            throw ExcepcionOperacion.prohibido();
        }
        if (resenas.existeOpinion(inmueble.getIdInmueble(), autor.getIdUsuario(), codigo)) {
            throw ExcepcionOperacion.conflicto("Ese contrato ya tiene una opinión registrada.");
        }
        ResenaVerificada nueva = new ResenaVerificada(inmueble.getIdInmueble(), inmueble.getTitulo(),
                autor.getNombreCompleto(), codigo, notas[0], notas[1], notas[2], notas[3], notas[4], notas[5], comentario);
        nueva.setIdAutor(autor.getIdUsuario());
        resenas.saveAndFlush(nueva);
        actualizarPromedio(inmueble);
        return nueva;
    }

    @Transactional
    public void moderar(Long identificador) {
        sesiones.exigirRol("ADMIN");
        Validaciones.identificador(identificador);
        ResenaVerificada resena = resenas.findById(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        Inmueble inmueble = inmuebles.buscarBloqueado(resena.getIdInmueble()).orElseThrow(ExcepcionOperacion::noEncontrado);
        resena.setVisible(false);
        resenas.saveAndFlush(resena);
        actualizarPromedio(inmueble);
    }

    @Transactional(readOnly = true)
    public List<ResenaVerificada> listarPublicas() { return resenas.listarPublicadas(); }

    @Transactional(readOnly = true)
    public Set<Long> inmueblesQuePuedeCalificar(Long idCuenta) {
        return acreditaciones.inmueblesDisponibles(idCuenta);
    }

    @Transactional
    public void acreditarPorCorreo(Long idInmueble, String correo, String codigo, String observacion) {
        sesiones.exigirRol("ADMIN");
        Long idInquilino = usuarios.buscarPorCorreo(Validaciones.correo(correo))
                .orElseThrow(() -> ExcepcionOperacion.datosInvalidos("No hay una cuenta registrada con ese correo."))
                .getIdUsuario();
        acreditar(idInmueble, idInquilino, codigo, observacion);
    }

    @Transactional
    public AcreditacionResena acreditar(Long idInmueble, Long idInquilino, String codigo, String observacion) {
        var administrador = sesiones.exigirRol("ADMIN");
        Validaciones.identificador(idInmueble);
        Validaciones.identificador(idInquilino);
        String referencia = Validaciones.texto(codigo, 4, 40, "contrato");
        String sustento = Validaciones.texto(observacion, 10, 500, "sustento de revisión manual");
        Inmueble inmueble = inmuebles.buscarBloqueado(idInmueble).orElseThrow(ExcepcionOperacion::noEncontrado);
        var inquilino = usuarios.findById(idInquilino).orElseThrow(ExcepcionOperacion::noEncontrado);
        if (!ServicioInmuebles.aprobado(inmueble) || !"ACTIVO".equals(inquilino.getEstadoCuenta())
                || idInquilino.equals(inmueble.getIdPropietario()) || idInquilino.equals(administrador.getIdUsuario())) {
            throw ExcepcionOperacion.prohibido();
        }
        if (acreditaciones.existe(idInmueble, idInquilino, referencia)) {
            throw ExcepcionOperacion.conflicto("La acreditación ya existe.");
        }
        AcreditacionResena nueva = new AcreditacionResena();
        nueva.setIdInmueble(idInmueble);
        nueva.setIdInquilino(idInquilino);
        nueva.setIdAdministrador(administrador.getIdUsuario());
        nueva.setCodigoContrato(referencia);
        nueva.setObservacion(sustento);
        nueva.setFechaAcreditacion(OffsetDateTime.now(ZoneOffset.UTC));
        return acreditaciones.saveAndFlush(nueva);
    }

    private void actualizarPromedio(Inmueble inmueble) {
        Double promedio = resenas.calcularPromedio(inmueble.getIdInmueble());
        inmueble.setPromedioResenas(promedio == null ? java.math.BigDecimal.ZERO
                : java.math.BigDecimal.valueOf(promedio).setScale(2, java.math.RoundingMode.HALF_UP));
    }
}
