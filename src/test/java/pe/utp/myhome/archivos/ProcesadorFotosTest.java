package pe.utp.myhome.archivos;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Objects;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProcesadorFotosTest {
    private final ProcesadorFotos procesador = new ProcesadorFotos();

    @Test
    void conservaLaImagenDeUnWebpTransparenteYDeSusConversiones() throws IOException {
        byte[] original = webp();
        BufferedImage transparente = ImageIO.read(new ByteArrayInputStream(original));
        assertThat(transparente.getColorModel().hasAlpha()).isTrue();
        var opaca = new BufferedImage(320, 240, BufferedImage.TYPE_INT_RGB);
        var dibujo = opaca.createGraphics();
        try {
            dibujo.drawImage(transparente, 0, 0, Color.WHITE, null);
        } finally {
            dibujo.dispose();
        }

        verificarFoto(procesador.preparar("original.webp", original));
        verificarFoto(procesador.preparar("convertida.png", convertir(transparente, "png")));
        verificarFoto(procesador.preparar("convertida.jpg", convertir(opaca, "jpeg")));
        verificarFoto(procesador.preparar("renombrada.png", original));
    }

    @Test
    void rechazaUnWebpTruncadoAunqueElNombreSeaJpg() throws IOException {
        byte[] sinDatos = Arrays.copyOf(webp(), 24);
        assertThatThrownBy(() -> procesador.preparar("incompleta.jpg", sinDatos))
                .isInstanceOf(ExcepcionOperacion.class).hasMessageContaining("incompleta.jpg", "JPG, PNG o WebP válido");
    }

    private void verificarFoto(ArchivosPreparados.Foto archivo) throws IOException {
        assertThat(archivo.contenido()).startsWith((byte) 0xff, (byte) 0xd8);
        assertThat(archivo.miniatura()).startsWith((byte) 0xff, (byte) 0xd8);
        BufferedImage imagen = ImageIO.read(new ByteArrayInputStream(archivo.contenido()));
        assertThat(imagen.getWidth()).isEqualTo(320);
        assertThat(imagen.getHeight()).isEqualTo(240);
        assertThat(imagen.getRGB(10, 10)).isEqualTo(Color.WHITE.getRGB());
        assertThat(new Color(imagen.getRGB(160, 120)).getBlue()).isGreaterThan(150);
    }

    private byte[] convertir(BufferedImage imagen, String formato) throws IOException {
        var salida = new ByteArrayOutputStream();
        assertThat(ImageIO.write(imagen, formato, salida)).isTrue();
        return salida.toByteArray();
    }

    private byte[] webp() throws IOException {
        try (var entrada = Objects.requireNonNull(getClass().getResourceAsStream("/fotos/muestra-transparente.webp"))) {
            return entrada.readAllBytes();
        }
    }
}
