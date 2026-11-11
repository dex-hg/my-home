package pe.utp.myhome.archivos;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

final class OrientacionJpeg {
    private OrientacionJpeg() { }

    static int leer(byte[] foto) {
        int posicion = 2;
        while (posicion + 4 <= foto.length && foto[posicion] == (byte) 0xff) {
            int marcador = Byte.toUnsignedInt(foto[posicion + 1]);
            if (marcador == 0xda || marcador == 0xd9) { break; }
            if (marcador == 0xff) {
                posicion++;
                continue;
            }
            int longitud = Byte.toUnsignedInt(foto[posicion + 2]) * 256 + Byte.toUnsignedInt(foto[posicion + 3]);
            int siguiente = posicion + 2 + longitud;
            if (longitud < 2 || siguiente > foto.length) { break; }
            if (marcador == 0xe1 && longitud >= 16 && esExif(foto, posicion + 4)) {
                return leerTiff(ByteBuffer.wrap(foto, posicion + 10, longitud - 8).slice());
            }
            posicion = siguiente;
        }
        return 1;
    }

    private static boolean esExif(byte[] foto, int inicio) {
        return foto[inicio] == 'E' && foto[inicio + 1] == 'x' && foto[inicio + 2] == 'i'
                && foto[inicio + 3] == 'f' && foto[inicio + 4] == 0 && foto[inicio + 5] == 0;
    }

    private static int leerTiff(ByteBuffer datos) {
        int orden = Short.toUnsignedInt(datos.getShort(0));
        if (orden == 0x4949) { datos.order(ByteOrder.LITTLE_ENDIAN); }
        else if (orden != 0x4d4d) { return 1; }
        if (datos.getShort(2) != 42) { return 1; }
        int inicio = datos.getInt(4);
        if (inicio < 8 || inicio > datos.limit() - 2) { return 1; }
        int campos = Short.toUnsignedInt(datos.getShort(inicio));
        for (int indice = 0, campo = inicio + 2; indice < campos && campo <= datos.limit() - 12; indice++, campo += 12) {
            if (datos.getShort(campo) == 0x0112 && datos.getShort(campo + 2) == 3 && datos.getInt(campo + 4) == 1) {
                int orientacion = Short.toUnsignedInt(datos.getShort(campo + 8));
                return orientacion >= 1 && orientacion <= 8 ? orientacion : 1;
            }
        }
        return 1;
    }
}
