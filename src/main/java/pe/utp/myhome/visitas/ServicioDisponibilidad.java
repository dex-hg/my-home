package pe.utp.myhome.visitas;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.IntStream;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.RepositorioInmuebles;
import pe.utp.myhome.seguridad.ServicioSesion;

@Service
public class ServicioDisponibilidad {
    private final RepositorioDisponibilidad horarios;
    private final RepositorioInmuebles inmuebles;
    private final ServicioSesion sesiones;

    public ServicioDisponibilidad(RepositorioDisponibilidad horarios, RepositorioInmuebles inmuebles, ServicioSesion sesiones) {
        this.horarios = horarios;
        this.inmuebles = inmuebles;
        this.sesiones = sesiones;
    }

    public record Horas(String inicio, String fin) { }
    public record Dia(String campo, String nombre, List<Horas> franjas) {
        public List<Horas> paraEditar(DatosDisponibilidad previa) {
            return previa == null ? franjas : horasPrevias(previa.entrada(campo));
        }
    }
    public record Excepcion(LocalDate fecha, String etiqueta, List<Horas> franjas) { }
    public record Editor(Inmueble inmueble, long version, boolean horarioPropio, List<Dia> semana,
                        List<Excepcion> excepciones, LocalDate hoy) { }

    @Transactional(readOnly = true)
    public Editor consultar(Long identificador) {
        Validaciones.identificador(identificador);
        Long propietario = sesiones.exigirRol("PROPIETARIO").getIdUsuario();
        Inmueble inmueble = inmuebles.findById(identificador).filter(fila -> propietario.equals(fila.getIdPropietario()))
                .orElseThrow(ExcepcionOperacion::noEncontrado);
        var horario = cargar(identificador);
        var semanal = horario.horarioPropio() ? horario.franjas() : CalendarioVisitas.SEMANA_PREDETERMINADA;
        var dias = Arrays.stream(DatosDisponibilidad.DiaSemana.values()).map(dia -> new Dia(dia.campo, dia.etiqueta,
                paraEditor(semanal.stream().filter(franja -> franja.diaSemana() != null && franja.diaSemana() == dia.numero()).toList())))
                .toList();
        LocalDate hoy = CalendarioVisitas.ahora().toLocalDate();
        var excepciones = horario.franjas().stream().filter(franja -> franja.fecha() != null && !franja.fecha().isBefore(hoy))
                .collect(Collectors.groupingBy(FranjaVisita::fecha)).entrySet().stream()
                .sorted(Map.Entry.comparingByKey()).map(fila -> new Excepcion(fila.getKey(),
                        CalendarioVisitas.diaVisible(fila.getKey()), paraEditor(fila.getValue()))).toList();
        return new Editor(inmueble, horario.version(), horario.horarioPropio(), dias, excepciones, hoy);
    }

    @Transactional
    public void guardarSemana(Long identificador, Long version, DatosDisponibilidad datos) {
        var franjas = datos.franjasValidadas();
        var horario = bloquear(identificador, version);
        horario.guardarSemana("propio".equals(datos.modalidad()), franjas);
        horarios.saveAndFlush(horario);
    }

    @Transactional
    public void guardarExcepcion(Long identificador, Long version, DatosDisponibilidad.DatosExcepcion datos) {
        LocalDate fecha = datos.fechaValidada();
        LocalDate hoy = CalendarioVisitas.ahora().toLocalDate();
        if (fecha.isBefore(hoy)) { throw ExcepcionOperacion.datosInvalidos("Selecciona hoy o una fecha futura en Lima."); }
        var franjas = datos.franjasValidadas(fecha);
        var horario = bloquear(identificador, version);
        horario.guardarExcepcion(fecha, franjas);
        horarios.saveAndFlush(horario);
    }

    @Transactional
    public void eliminarExcepcion(Long identificador, Long version, DatosDisponibilidad.DatosExcepcion datos) {
        var horario = bloquear(identificador, version);
        horario.guardarExcepcion(datos.fechaValidada(), List.of());
    }

    DisponibilidadVisitas cargar(Long inmueble) {
        return horarios.buscarConFranjas(inmueble).orElseGet(() -> new DisponibilidadVisitas(inmueble));
    }

    void exigirTurno(Long inmueble, OffsetDateTime inicio, OffsetDateTime ahora) {
        if (!inicio.isAfter(ahora) || inicio.isAfter(CalendarioVisitas.finVentana(ahora))) {
            throw ExcepcionOperacion.datosInvalidos("Selecciona un horario futuro dentro de los próximos 28 días.");
        }
        if (!CalendarioVisitas.turnosDe(inicio.toLocalDate(), cargar(inmueble)).contains(inicio)) {
            throw ExcepcionOperacion.conflicto("Ese turno ya no está disponible. Elige otro horario.");
        }
    }

    private DisponibilidadVisitas bloquear(Long identificador, Long version) {
        Validaciones.identificador(identificador);
        Long propietario = sesiones.exigirRol("PROPIETARIO").getIdUsuario();
        inmuebles.buscarBloqueado(identificador).filter(fila -> propietario.equals(fila.getIdPropietario()))
                .orElseThrow(ExcepcionOperacion::noEncontrado);
        var horario = cargar(identificador);
        if (version == null || version != horario.version()) {
            throw ExcepcionOperacion.conflicto("La disponibilidad cambió. Revisa el horario actual antes de guardar.");
        }
        return horario;
    }

    private List<Horas> paraEditor(List<FranjaVisita> franjas) {
        return franjas.stream().filter(franja -> franja.inicioMinuto() != null)
                .sorted(Comparator.comparing(FranjaVisita::inicioMinuto))
                .map(franja -> new Horas(franja.inicioVisible(), franja.finVisible())).toList();
    }

    public static List<Horas> horasPrevias(DatosDisponibilidad.EntradaDia datos) {
        if (datos == null) { return List.of(); }
        var inicios = datos.inicios() == null ? List.<String>of() : datos.inicios();
        var fines = datos.fines() == null ? List.<String>of() : datos.fines();
        return IntStream.range(0, Math.max(inicios.size(), fines.size()))
                .mapToObj(indice -> new Horas(horaPrevia(inicios, indice), horaPrevia(fines, indice))).toList();
    }

    private static String horaPrevia(List<String> valores, int indice) {
        String valor = indice < valores.size() ? Objects.toString(valores.get(indice), "") : "";
        return valor.length() <= 5 ? valor : "";
    }
}
