package pe.utp.myhome.inmuebles;

import pe.utp.myhome.compartido.ExcepcionOperacion;

public enum TipoVivienda {
    CASA("Casa", 20), DEPARTAMENTO("Departamento", 20), ESTUDIO("Estudio", 12), CUARTO("Cuarto", 5);

    private final String etiqueta;
    private final int areaMinima;

    TipoVivienda(String etiqueta, int areaMinima) {
        this.etiqueta = etiqueta;
        this.areaMinima = areaMinima;
    }

    public String getEtiqueta() { return etiqueta; }
    public int getAreaMinima() { return areaMinima; }

    public static TipoVivienda leer(String valor) {
        if (valor == null || valor.isBlank()) { return null; }
        try { return valueOf(valor); }
        catch (IllegalArgumentException excepcion) { throw ExcepcionOperacion.datosInvalidos("Selecciona un tipo de vivienda válido."); }
    }
}
