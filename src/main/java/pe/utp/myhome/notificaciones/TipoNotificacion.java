package pe.utp.myhome.notificaciones;

public enum TipoNotificacion {
    PROPUESTA_RECIBIDA("Nueva propuesta de alquiler", "miscitas", "propuesta-", "Ver propuesta"),
    PROPUESTA_ACEPTADA("Alquiler confirmado", "agenda", "propuesta-", "Ver confirmación"),
    PROPUESTA_RECHAZADA("Propuesta rechazada", "agenda", "propuesta-", "Ver respuesta"),
    PROPUESTA_RETIRADA("Propuesta retirada", "miscitas", "propuesta-", "Ver propuesta"),
    VISITA_CANCELADA_POR_ALQUILER("Visita cancelada por alquiler confirmado", "miscitas", "visita-", "Ver visita"),
    ANUNCIO_APROBADO("Anuncio aprobado", "historial-anuncio", "evento-", "Ver decisión"),
    ANUNCIO_RECHAZADO("Anuncio rechazado", "historial-anuncio", "evento-", "Ver motivo y seguimiento"),
    VISITA_RESERVADA("Nueva visita reservada", "agenda", "visita-", "Ver visita"),
    VISITA_CANCELADA_AL_PROPIETARIO("Visita cancelada", "agenda", "visita-", "Ver visita"),
    VISITA_CANCELADA_AL_VISITANTE("Visita cancelada", "miscitas", "visita-", "Ver visita"),
    VISITA_CANCELADA_POR_RECHAZO("Visita cancelada por retiro del anuncio", "miscitas", "visita-", "Ver visita");

    private final String titulo;
    private final String vista;
    private final String prefijo;
    private final String textoAccion;

    TipoNotificacion(String titulo, String vista, String prefijo, String textoAccion) {
        this.titulo = titulo;
        this.vista = vista;
        this.prefijo = prefijo;
        this.textoAccion = textoAccion;
    }

    public String titulo() { return titulo; }
    public String textoAccion() { return textoAccion; }
    public boolean esRevisionDeAnuncio() { return this == ANUNCIO_APROBADO || this == ANUNCIO_RECHAZADO; }
    public CategoriaAvisoCorreo categoriaCorreo() {
        return switch (this) {
            case ANUNCIO_APROBADO, ANUNCIO_RECHAZADO -> CategoriaAvisoCorreo.ANUNCIOS;
            case PROPUESTA_RECIBIDA, PROPUESTA_ACEPTADA, PROPUESTA_RECHAZADA, PROPUESTA_RETIRADA -> CategoriaAvisoCorreo.ALQUILERES;
            default -> CategoriaAvisoCorreo.VISITAS;
        };
    }
    public String destino(Long referencia, Long inmueble) {
        return "/?vista=" + vista + (esRevisionDeAnuncio() ? "&inmueble=" + inmueble : "") + "#" + prefijo + referencia;
    }
}
