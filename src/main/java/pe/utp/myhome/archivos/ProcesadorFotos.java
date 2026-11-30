package pe.utp.myhome.archivos;

import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.springframework.stereotype.Component;
import pe.utp.myhome.compartido.ExcepcionOperacion;

@Component
public class ProcesadorFotos {
    private static final Set<String> FORMATOS_ADMITIDOS = Set.of("jpeg", "png", "webp");
    private static final int LADO_IMAGEN = 1600;
    private static final int LADO_MINIATURA = 640;
    private static final long MAXIMO_PIXELES = 20_000_000;

    public ArchivosPreparados.Foto preparar(String nombre, byte[] contenido) {
        try (var entrada = new MemoryCacheImageInputStream(new ByteArrayInputStream(contenido))) {
            var lectores = ImageIO.getImageReaders(entrada);
            if (!lectores.hasNext()) { throw formato(nombre); }
            var lector = lectores.next();
            try {
                String tipo = lector.getFormatName().toLowerCase(Locale.ROOT);
                if (!FORMATOS_ADMITIDOS.contains(tipo)) { throw formato(nombre); }
                lector.setInput(entrada, true, true);
                int ancho = lector.getWidth(0);
                int alto = lector.getHeight(0);
                if (Math.min(ancho, alto) < 240 || Math.max(ancho, alto) > 6000
                        || (long) ancho * alto > MAXIMO_PIXELES) {
                    throw ExcepcionOperacion.datosInvalidos("La fotografía «" + nombre
                            + "» debe tener entre 240 y 6000 píxeles por lado y hasta 20 megapíxeles.");
                }
                var parametros = lector.getDefaultReadParam();
                int muestreo = Math.max(1, Math.max(ancho, alto) / LADO_IMAGEN);
                parametros.setSourceSubsampling(muestreo, muestreo, 0, 0);
                var origen = lector.read(0, parametros);
                int orientacion = "jpeg".equals(tipo) ? OrientacionJpeg.leer(contenido) : 1;
                var foto = ajustar(origen, LADO_IMAGEN, orientacion);
                return new ArchivosPreparados.Foto(nombre, jpeg(foto), jpeg(ajustar(foto, LADO_MINIATURA, 1)));
            } finally {
                lector.dispose();
            }
        } catch (IOException | IllegalArgumentException excepcion) {
            throw formato(nombre);
        }
    }

    private ExcepcionOperacion formato(String nombre) {
        return ExcepcionOperacion.datosInvalidos("No pudimos leer la fotografía «" + nombre
                + "». Usa un archivo JPG, PNG o WebP válido.");
    }

    private BufferedImage ajustar(BufferedImage origen, int lado, int orientacion) {
        int anchoOriginal = origen.getWidth();
        int altoOriginal = origen.getHeight();
        int ancho = orientacion >= 5 ? altoOriginal : anchoOriginal;
        int alto = orientacion >= 5 ? anchoOriginal : altoOriginal;
        double escala = Math.min(1, (double) lado / Math.max(ancho, alto));
        int anchoFinal = Math.max(1, (int) Math.round(ancho * escala));
        int altoFinal = Math.max(1, (int) Math.round(alto * escala));
        BufferedImage destino = new BufferedImage(anchoFinal, altoFinal, BufferedImage.TYPE_INT_RGB);
        var dibujo = destino.createGraphics();
        try {
            dibujo.setColor(Color.WHITE);
            dibujo.fillRect(0, 0, anchoFinal, altoFinal);
            dibujo.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            dibujo.scale((double) anchoFinal / ancho, (double) altoFinal / alto);
            dibujo.drawImage(origen, transformar(orientacion, anchoOriginal, altoOriginal), null);
        } finally {
            dibujo.dispose();
        }
        return destino;
    }

    private AffineTransform transformar(int orientacion, int ancho, int alto) {
        return switch (orientacion) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, ancho, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, ancho, alto);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, alto);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, alto, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, alto, ancho);
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, ancho);
            default -> new AffineTransform();
        };
    }

    private byte[] jpeg(BufferedImage imagen) throws IOException {
        var escritor = ImageIO.getImageWritersByFormatName("jpeg").next();
        var bytes = new ByteArrayOutputStream();
        try (var salida = new MemoryCacheImageOutputStream(bytes)) {
            escritor.setOutput(salida);
            var parametros = escritor.getDefaultWriteParam();
            parametros.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            parametros.setCompressionQuality(0.84f);
            escritor.write(null, new IIOImage(imagen, null, null), parametros);
            salida.flush();
            return bytes.toByteArray();
        } finally {
            escritor.dispose();
        }
    }
}
