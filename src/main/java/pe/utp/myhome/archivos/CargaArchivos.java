package pe.utp.myhome.archivos;

import java.util.List;
import org.springframework.web.multipart.MultipartFile;

public record CargaArchivos(MultipartFile sustento, List<MultipartFile> fotos, List<Long> retirarFoto, String portadaFoto) { }
