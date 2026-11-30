package pe.utp.myhome.archivos;

import java.util.List;

public record ArchivosPreparados(Sustento sustento, List<Foto> fotos, List<Long> retirar, String portada) {
    public static final int MAXIMO_BYTES = 3 * 1024 * 1024;
    public static final int MAXIMO_FOTOS = 10;
    public static final ArchivosPreparados VACIOS = new ArchivosPreparados(null, List.of(), List.of(), "");

    public record Sustento(String nombre, byte[] contenido) { }
    public record Foto(String nombre, byte[] contenido, byte[] miniatura) { }

    public boolean cambiaFotos() { return !fotos.isEmpty() || !retirar.isEmpty() || !portada.isEmpty(); }
}
