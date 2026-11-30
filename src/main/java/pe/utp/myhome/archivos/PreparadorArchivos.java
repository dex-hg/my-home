package pe.utp.myhome.archivos;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import static pe.utp.myhome.archivos.ArchivosPreparados.MAXIMO_BYTES;
import static pe.utp.myhome.archivos.ArchivosPreparados.MAXIMO_FOTOS;

@Component
public class PreparadorArchivos {
    private final ValidadorSustento validador;
    private final ProcesadorFotos procesador;

    public PreparadorArchivos(ValidadorSustento validador, ProcesadorFotos procesador) {
        this.validador = validador;
        this.procesador = procesador;
    }

    public ArchivosPreparados preparar(CargaArchivos carga) {
        if (carga == null) { return ArchivosPreparados.VACIOS; }
        List<MultipartFile> fotos = carga.fotos() == null ? List.of() : carga.fotos().stream()
                .filter(this::fueSeleccionado).toList();
        List<Long> retirar = carga.retirarFoto() == null ? List.of() : carga.retirarFoto();
        String portada = carga.portadaFoto() == null ? "" : carga.portadaFoto();
        if (fotos.size() > MAXIMO_FOTOS || retirar.size() > MAXIMO_FOTOS) {
            throw ExcepcionOperacion.datosInvalidos("Selecciona hasta " + MAXIMO_FOTOS + " fotografías por anuncio.");
        }
        if (portada.length() > 30) {
            throw ExcepcionOperacion.datosInvalidos("Elige una fotografía válida para la portada.");
        }
        List<ArchivosPreparados.Foto> preparadas = new ArrayList<>(fotos.size());
        for (MultipartFile foto : fotos) {
            String nombre = nombreSeguro(foto, "fotografía");
            preparadas.add(procesador.preparar(nombre, leer(foto, "La fotografía «" + nombre + "»")));
        }
        return new ArchivosPreparados(prepararSustento(carga.sustento()), List.copyOf(preparadas),
                List.copyOf(retirar), portada);
    }

    private ArchivosPreparados.Sustento prepararSustento(MultipartFile archivo) {
        if (!fueSeleccionado(archivo)) { return null; }
        return prepararPdf(archivo, "sustento.pdf", "El sustento");
    }

    public ArchivosPreparados.Sustento prepararContrato(MultipartFile archivo) {
        if (!fueSeleccionado(archivo)) { throw ExcepcionOperacion.datosInvalidos("Selecciona el contrato firmado en PDF."); }
        return prepararPdf(archivo, "contrato.pdf", "El contrato");
    }

    private ArchivosPreparados.Sustento prepararPdf(MultipartFile archivo, String alternativo, String descripcion) {
        String nombre = nombreSeguro(archivo, alternativo);
        if (!nombre.toLowerCase(Locale.ROOT).endsWith(".pdf")) { nombre += ".pdf"; }
        byte[] contenido = leer(archivo, descripcion + " «" + nombre + "»");
        validador.validar(contenido, nombre);
        return new ArchivosPreparados.Sustento(nombre, contenido);
    }

    private boolean fueSeleccionado(MultipartFile archivo) {
        return archivo != null && (!archivo.isEmpty()
                || archivo.getOriginalFilename() != null && !archivo.getOriginalFilename().isEmpty());
    }

    private byte[] leer(MultipartFile archivo, String descripcion) {
        if (archivo.isEmpty() || archivo.getSize() > MAXIMO_BYTES) {
            throw ExcepcionOperacion.datosInvalidos(descripcion + " debe tener contenido y pesar como máximo 3 MB.");
        }
        try {
            return archivo.getBytes();
        } catch (IOException excepcion) {
            throw new ExcepcionOperacion(HttpStatus.BAD_REQUEST, "No pudimos leer " + descripcion + ". Selecciónalo otra vez.");
        }
    }

    private String nombreSeguro(MultipartFile archivo, String alternativo) {
        String recibido = archivo.getOriginalFilename();
        if (recibido == null) { return alternativo; }
        recibido = recibido.replace('\\', '/');
        String nombre = recibido.substring(recibido.lastIndexOf('/') + 1)
                .replaceAll("[\\p{Cc}\\p{Cf}]", "").strip();
        if (nombre.isEmpty()) { return alternativo; }
        int longitud = Math.min(nombre.codePointCount(0, nombre.length()), 120);
        return nombre.substring(0, nombre.offsetByCodePoints(0, longitud));
    }
}
