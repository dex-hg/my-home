package pe.utp.myhome.notificaciones;

public enum TipoNotificacion {
    PROPUESTA_RECIBIDA("Nueva propuesta de alquiler", "miscitas", "propuesta-", "Ver propuesta"),
    PROPUESTA_ACEPTADA("Alquiler confirmado", "agenda", "propuesta-", "Ver confirmación"),
    PROPUESTA_RECHAZADA("Propuesta rechazada", "agenda", "propuesta-", "Ver respuesta"),
    PROPUESTA_RETIRADA("Propuesta retirada", "miscitas", "propuesta-", "Ver propuesta"),
    VISITA_CANCELADA_POR_ALQUILER("Visita cancelada por alquiler confirmado", "miscitas", "visita-", "Ver visita");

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
    public String destino(Long referencia) { return "/?vista=" + vista + "#" + prefijo + referencia; }
}
