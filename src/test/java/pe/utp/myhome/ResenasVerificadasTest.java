package pe.utp.myhome;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.resenas.DatosResena;
import pe.utp.myhome.resenas.ServicioResenas;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ResenasVerificadasTest extends PruebasBackendBase {
    @Autowired ServicioResenas servicio;

    private DatosResena opinion(Inmueble inmueble, int nota) {
        return new DatosResena(inmueble.getIdInmueble(), "CONTRATO-FICTICIO", nota, nota, nota, nota, nota, nota,
                "Comentario ficticio de una prueba de regresión.");
    }

    private void acreditar(Usuario administrador, Usuario inquilino, Inmueble inmueble) {
        actuarComo(administrador);
        servicio.acreditar(inmueble.getIdInmueble(), inquilino.getIdUsuario(), "CONTRATO-FICTICIO",
                "Revisión manual simulada únicamente en la base de pruebas.");
    }

    @Test
    void mesaAcreditaYLaInterfazSoloOfreceLaResenaALaCuentaElegible() throws Exception {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var visitante = cuenta("Visitante", "INQUILINO");
        var administrador = cuenta("Administrador", "ADMIN");
        var inmueble = propiedad(propietario);
        String ficha = "/?vista=buscar&accion=ficha&inmueble=" + inmueble.getIdInmueble();
        String modal = "id=\"modalResena" + inmueble.getIdInmueble() + "\"";
        String antes = navegador.perform(get(ficha).with(como(visitante))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(antes).doesNotContain(modal);
        navegador.perform(post("/admin/resenas/acreditar-formulario").with(como(administrador))
                .with(csrf()).param("idInmueble", inmueble.getIdInmueble().toString())
                .param("correoInquilino", visitante.getCorreo()).param("codigoContrato", "CONTRATO-FICTICIO")
                .param("observacion", "Acreditación ficticia de la prueba."))
                .andExpect(redirectedUrl("/?vista=admin&seccion=contratos#acreditar-resena"));
        String despues = navegador.perform(get(ficha).with(como(visitante))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(despues).contains(modal).doesNotContain("CONTRATO-FICTICIO");
        actuarComo(visitante);
        servicio.publicar(opinion(inmueble, 5));
        String publica = navegador.perform(get(ficha)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(publica).contains("Comentario ficticio de una prueba").doesNotContain("CONTRATO-FICTICIO");
    }

    @Test
    void codigoEscritoPorUsuarioNoAcreditaUnContrato() {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var inquilino = cuenta("Inquilino", "INQUILINO");
        var inmueble = propiedad(propietario);
        actuarComo(inquilino);
        assertThatThrownBy(() -> servicio.publicar(opinion(inmueble, 5))).isInstanceOf(ExcepcionOperacion.class);
        assertThat(resenas.count()).isZero();
    }

    @Test
    void notasOmitidasNoSeSustituyenPorCinco() throws Exception {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var inquilino = cuenta("Inquilino", "INQUILINO");
        var inmueble = propiedad(propietario);
        navegador.perform(post("/resenas/publicar").with(como(inquilino)).with(csrf())
                .param("idInmueble", inmueble.getIdInmueble().toString()).param("codigoContratoCerrado", "CODIGO-FALSO")
                .param("comentario", "Comentario ficticio sin puntuaciones."))
                .andExpect(status().isBadRequest());
        assertThat(resenas.count()).isZero();
    }

    @Test
    void promedioIncluyeTodasLasResenasYSeRecalculaAlModerar() {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var administrador = cuenta("Administrador", "ADMIN");
        var primero = cuenta("Primer inquilino", "INQUILINO");
        var segundo = cuenta("Segundo inquilino", "INQUILINO");
        var inmueble = propiedad(propietario);
        acreditar(administrador, primero, inmueble);
        acreditar(administrador, segundo, inmueble);
        actuarComo(primero);
        servicio.publicar(opinion(inmueble, 5));
        actuarComo(segundo);
        var ultima = servicio.publicar(opinion(inmueble, 1));
        assertThat(inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getPromedioResenas()).isEqualByComparingTo("3.00");
        actuarComo(administrador);
        servicio.moderar(ultima.getIdResena());
        assertThat(inmuebles.findById(inmueble.getIdInmueble()).orElseThrow().getPromedioResenas()).isEqualByComparingTo("5.00");
        assertThat(resenas.count()).isEqualTo(2);
        assertThat(servicio.listarPublicas()).hasSize(1);
    }

    @Test
    void contratoNoPuedePublicarseDosVecesPorLaMismaCuenta() {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var administrador = cuenta("Administrador", "ADMIN");
        var inquilino = cuenta("Inquilino", "INQUILINO");
        var inmueble = propiedad(propietario);
        acreditar(administrador, inquilino, inmueble);
        actuarComo(inquilino);
        servicio.publicar(opinion(inmueble, 4));
        assertThatThrownBy(() -> servicio.publicar(opinion(inmueble, 4))).isInstanceOf(ExcepcionOperacion.class);
        assertThat(resenas.count()).isEqualTo(1);
    }

    @Test
    void autorSeObtieneDeLaCuentaAunqueSeEnvieOtroNombre() throws Exception {
        var propietario = cuenta("Propietario", "PROPIETARIO");
        var administrador = cuenta("Administrador", "ADMIN");
        var inquilino = cuenta("Autor real", "INQUILINO");
        var inmueble = propiedad(propietario);
        acreditar(administrador, inquilino, inmueble);
        navegador.perform(post("/resenas/publicar").with(como(inquilino)).with(csrf())
                .param("idInmueble", inmueble.getIdInmueble().toString()).param("codigoContratoCerrado", "CONTRATO-FICTICIO")
                .param("nombreAutor", "Autor suplantado").param("tituloInmueble", "Título suplantado")
                .param("ptsComunicacion", "5").param("ptsVeracidadFotos", "5").param("ptsTratoMascotas", "5")
                .param("ptsInstalaciones", "5").param("ptsSeguridadRuidoSjl", "5").param("ptsCumplimiento", "5")
                .param("comentario", "Comentario ficticio con una autoría comprobada."))
                .andExpect(status().is3xxRedirection());
        var opinion = resenas.findAll().get(0);
        assertThat(opinion.getIdAutor()).isEqualTo(inquilino.getIdUsuario());
        assertThat(opinion.getNombreAutor()).isEqualTo("Autor real");
        assertThat(opinion.getTituloInmueble()).isEqualTo(inmueble.getTitulo());
    }

    @Test
    void usuarioNoAdministrativoNoPuedeAcreditarResenas() throws Exception {
        var inquilino = cuenta("Inquilino", "INQUILINO");
        navegador.perform(post("/admin/resenas/acreditar").with(como(inquilino)).with(csrf())
                .param("idInmueble", "1").param("idInquilino", inquilino.getIdUsuario().toString())
                .param("codigoContrato", "CONTRATO-FALSO").param("observacion", "Intento ficticio sin permisos."))
                .andExpect(status().isForbidden());
        assertThat(acreditaciones.count()).isZero();
    }
}
