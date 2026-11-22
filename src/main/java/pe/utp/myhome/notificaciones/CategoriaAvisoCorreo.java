package pe.utp.myhome.notificaciones;

import pe.utp.myhome.cuenta.Usuario;

public enum CategoriaAvisoCorreo {
    VISITAS(1), ANUNCIOS(2), ALQUILERES(4), BUSQUEDAS(8);

    private final int indicador;
    CategoriaAvisoCorreo(int indicador) { this.indicador = indicador; }

    public boolean habilitada(Usuario usuario) { return (usuario.getAvisosCorreo() & indicador) != 0; }

    static int preferencias(boolean visitas, boolean anuncios, boolean alquileres, boolean busquedas) {
        return (visitas ? VISITAS.indicador : 0) | (anuncios ? ANUNCIOS.indicador : 0)
                | (alquileres ? ALQUILERES.indicador : 0) | (busquedas ? BUSQUEDAS.indicador : 0);
    }
}
