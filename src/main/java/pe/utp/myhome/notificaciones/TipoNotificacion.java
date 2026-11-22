package pe.utp.myhome.notificaciones;

import pe.utp.myhome.cuenta.Usuario;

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
    VISITA_CANCELADA_POR_RECHAZO("Visita cancelada por retiro del anuncio", "miscitas", "visita-", "Ver visita"),
    VISITA_VETO_AGENDA("Visita cancelada por veto de cuenta", "agenda", "visita-", "Ver visita"),
    VISITA_VETO_VISITANTE("Visita cancelada por veto de cuenta", "miscitas", "visita-", "Ver visita"),
    VISITA_UBICACION_CORREGIDA("Ubicación de una visita actualizada", "miscitas", "", "Ver mis visitas"),
    PROPUESTA_VETO_DUENO("Propuesta retirada por veto de cuenta", "agenda", "propuesta-", "Ver propuesta"),
    PROPUESTA_VETO_INQUILINO("Propuesta retirada por veto de cuenta", "miscitas", "propuesta-", "Ver propuesta"),
    CUENTA_VETADA("Veto temporal de tu cuenta", "cuenta", "", "Ir a Mi cuenta"),
    CONTRASENA_RESTABLECIDA("Contraseña actualizada", "cuenta", "", "Ir a Mi cuenta"),
    COINCIDENCIA_BUSQUEDA("Coincidencia con tus búsquedas", "buscar", "", "Ver anuncio"),
    MENSAJE_CHAT("Nuevo mensaje", "mensajes", "", "Abrir conversación"),
    REPORTE_CHAT("Nuevo reporte de mensajes", "admin", "", "Revisar reporte");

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
            case COINCIDENCIA_BUSQUEDA -> CategoriaAvisoCorreo.BUSQUEDAS;
            case PROPUESTA_RECIBIDA, PROPUESTA_ACEPTADA, PROPUESTA_RECHAZADA, PROPUESTA_RETIRADA,
                 PROPUESTA_VETO_DUENO, PROPUESTA_VETO_INQUILINO -> CategoriaAvisoCorreo.ALQUILERES;
            case CUENTA_VETADA, CONTRASENA_RESTABLECIDA, MENSAJE_CHAT, REPORTE_CHAT -> null;
            default -> CategoriaAvisoCorreo.VISITAS;
        };
    }

    boolean autorizaCorreo(Usuario cuenta) {
        CategoriaAvisoCorreo categoria = categoriaCorreo();
        return cuenta.isCorreoVerificado() && (this == CUENTA_VETADA || this == CONTRASENA_RESTABLECIDA
                || (categoria != null && "ACTIVO".equals(cuenta.getEstadoCuenta()) && categoria.habilitada(cuenta)));
    }

    public String destino(Long referencia, Long inmueble) {
        if (this == MENSAJE_CHAT) { return "/mensajes/avisos/" + referencia; }
        if (this == REPORTE_CHAT) { return "/?vista=admin&seccion=reportes-chat&reporte=" + referencia; }
        if (this == COINCIDENCIA_BUSQUEDA) { return "/?vista=buscar&inmueble=" + referencia + "&accion=ficha"; }
        if (prefijo.isEmpty()) { return "/?vista=" + vista; }
        return "/?vista=" + vista + (esRevisionDeAnuncio() ? "&inmueble=" + inmueble : "") + "#" + prefijo + referencia;
    }
}
