package pe.utp.myhome;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import pe.utp.myhome.model.CitaVisita;
import pe.utp.myhome.model.Inmueble;
import pe.utp.myhome.model.ResenaVerificada;
import pe.utp.myhome.model.Usuario;
import pe.utp.myhome.repository.CitaVisitaRepository;
import pe.utp.myhome.repository.InmuebleRepository;
import pe.utp.myhome.repository.ResenaRepository;
import pe.utp.myhome.repository.UsuarioRepository;

@SpringBootApplication
public class MyHomeApplication {

    public static void main(String[] args) {
        SpringApplication.run(MyHomeApplication.class, args);
    }

    @Bean
    public CommandLineRunner cargarDatosInicialesSjl(InmuebleRepository inmuebleRepo,
                                                     CitaVisitaRepository citaRepo,
                                                     ResenaRepository resenaRepo,
                                                     UsuarioRepository usuarioRepo,
                                                     JdbcTemplate jdbcTemplate) {
        return args -> {
            try {
                jdbcTemplate.execute("ALTER TABLE inmuebles ALTER COLUMN peso_maximo_kg DROP NOT NULL");
            } catch (Exception ignored) {
            }

            if (usuarioRepo.count() == 0) {
                usuarioRepo.save(new Usuario("Eber Villacorta", "admin@myhome.pe", "123456", "70112233", "ADMIN"));
                usuarioRepo.save(new Usuario("Andrea Salazar Quispe", "andrea@correo.pe", "123456", "74125896", "INQUILINO"));
                usuarioRepo.save(new Usuario("Carlos Mendoza Quispe", "carlos@correo.pe", "123456", "41258963", "PROPIETARIO"));
                usuarioRepo.save(new Usuario("Rosa Elena Vargas", "rosa@correo.pe", "123456", "45896321", "PROPIETARIO"));
            } else {
                usuarioRepo.findAll().forEach(u -> {
                    u.sincronizarCamposPostgres();
                    usuarioRepo.save(u);
                });
            }

            if (inmuebleRepo.count() == 0) {
                Inmueble inm1 = inmuebleRepo.save(new Inmueble(
                        "Departamento Familiar en Bayóvar",
                        "Alquiler",
                        "Bayóvar",
                        "Av. Fernando Wiesse cdra. 32, a 2 cuadras de Estación Bayóvar, SJL",
                        1250.00, 1250.00, 86, 3,
                        "Jorge Luis Huamán Rojas",
                        "Partida Registral SUNARP",
                        "SUNARP-P11390412",
                        "PROPIETARIO VERIFICADO",
                        "Familia con hijos, pareja o persona sola", 3,
                        true, "Perros y Gatos", 2,
                        "Ideal para pareja con hasta 3 hijos; sala iluminada, balcón ventilado y convivencia ordenada.",
                        4.9,
                        "https://images.unsplash.com/photo-1522708323590-d24dbb6b0267?auto=format&fit=crop&w=800&q=80",
                        -11.9592, -76.9875
                ));

                inmuebleRepo.save(new Inmueble(
                        "Departamento en Condominio Campoy",
                        "Alquiler",
                        "Campoy",
                        "Av. Malecón Checa con Av. Principal de Campoy, SJL",
                        1100.00, 1100.00, 74, 2,
                        "María Fernanda Quispe",
                        "Partida Registral SUNARP",
                        "SUNARP-P11204985",
                        "PROPIETARIO VERIFICADO",
                        "Familia con hijos, pareja o persona sola", 2,
                        true, "Perros y Gatos", 1,
                        "Condominio familiar frente a parque en Urb. Campoy; ideal para pareja con 1 o 2 hijos.",
                        4.8,
                        "https://images.unsplash.com/photo-1502672260266-1c1ef2d93688?auto=format&fit=crop&w=800&q=80",
                        -12.0195, -76.9690
                ));

                Inmueble inm3 = inmuebleRepo.save(new Inmueble(
                        "Departamento en Urb. Zárate",
                        "Alquiler",
                        "Zárate",
                        "Av. Gran Chimú cdra. 8, Urb. Zárate, SJL",
                        950.00, 950.00, 68, 2,
                        "Carlos Mendoza Quispe",
                        "Partida Registral SUNARP",
                        "SUNARP-P11048291",
                        "PROPIETARIO VERIFICADO",
                        "Familia con hijos, pareja o persona sola", 2,
                        true, "Perros y Gatos", 2,
                        "Ingreso independiente a 4 cuadras de Estación Pirámide del Sol; ideal para pareja e hijos.",
                        4.9,
                        "https://images.unsplash.com/photo-1493809842364-78817add7ffb?auto=format&fit=crop&w=800&q=80",
                        -12.0228, -77.0035
                ));

                inmuebleRepo.save(new Inmueble(
                        "Departamento Amplio en Canto Grande",
                        "Alquiler",
                        "Canto Grande",
                        "Av. Canto Grande cdra. 25, Paradero 10, SJL",
                        1200.00, 1200.00, 90, 3,
                        "Rosa Elena Vargas (Apoderada)",
                        "Carta Poder Legalizada + Recibo Enel",
                        "NOTARIA-SJL-CP8842",
                        "REPRESENTANTE AUTORIZADO",
                        "Familia con hijos, pareja o persona sola", 3,
                        true, "Perros y Gatos", 2,
                        "Terraza amplia ideal para familia con hasta 3 hijos y hasta 2 mascotas.",
                        4.8,
                        "https://images.unsplash.com/photo-1560448204-e02f11c3d0e2?auto=format&fit=crop&w=800&q=80",
                        -11.9815, -77.0012
                ));

                Inmueble inm5 = inmuebleRepo.save(new Inmueble(
                        "Casa Familiar en Las Flores",
                        "Alquiler",
                        "Las Flores",
                        "Av. Las Flores de Primavera cdra. 14, Paradero 8, SJL",
                        1500.00, 1500.00, 118, 4,
                        "Héctor Valdivia Rojas",
                        "Partida Registral SUNARP",
                        "SUNARP-P11589201",
                        "PROPIETARIO VERIFICADO",
                        "Familia con hijos, pareja o persona sola", 4,
                        true, "Perros y Gatos", 3,
                        "Primer piso con patio interno propio; excelente para familia numerosa con hijos.",
                        5.0,
                        "https://images.unsplash.com/photo-1512917774080-9991f1c4c750?auto=format&fit=crop&w=800&q=80",
                        -12.0085, -77.0058
                ));

                inmuebleRepo.save(new Inmueble(
                        "Departamento en Caja de Agua",
                        "Alquiler",
                        "Caja de Agua",
                        "Av. Próceres de la Independencia cdra. 3, Estación Caja de Agua, SJL",
                        1050.00, 1050.00, 70, 2,
                        "Lucía Paredes Soto (Apoderada)",
                        "Carta Poder Legalizada + Hoja PU",
                        "NOTARIA-SJL-CP9104",
                        "REPRESENTANTE AUTORIZADO",
                        "Familia con hijos, pareja o persona sola", 2,
                        true, "Perros y Gatos", 1,
                        "A 2 minutos de la Línea 1 del Metro y Vía Evitamiento; acepta pareja con hasta 2 hijos.",
                        4.8,
                        "https://images.unsplash.com/photo-1484154218962-a197022b5858?auto=format&fit=crop&w=800&q=80",
                        -12.0295, -77.0128
                ));

                inmuebleRepo.save(new Inmueble(
                        "Minidepartamento en Mangomarca",
                        "Alquiler Temporal",
                        "Mangomarca",
                        "Av. Santuario cdra. 18, Urb. Mangomarca, SJL",
                        750.00, 750.00, 48, 1,
                        "Pedro Pablo Cárdenas",
                        "Hoja Resumen PU Municipal + DNI",
                        "HR-PU-SJL-2026-091",
                        "PENDIENTE DE VALIDACIÓN",
                        "Pareja o persona sola", 0,
                        true, "Solo Gatos", 1,
                        "Zona residencial tranquila frente a parque; ideal para persona sola o pareja sin hijos.",
                        4.7,
                        "https://images.unsplash.com/photo-1536376072261-38c75010e6c9?auto=format&fit=crop&w=800&q=80",
                        -12.0122, -76.9810
                ));

                inmuebleRepo.save(new Inmueble(
                        "Departamento en San Carlos",
                        "Alquiler",
                        "San Carlos",
                        "Av. El Sol con Av. Próceres, cerca a Estación San Carlos, SJL",
                        920.00, 920.00, 64, 2,
                        "Carmen Rosa Gutiérrez",
                        "Partida Registral SUNARP",
                        "SUNARP-P11873410",
                        "PROPIETARIO VERIFICADO",
                        "Familia con hijos, pareja o persona sola", 1,
                        false, "Sin mascotas", 0,
                        "A 3 cuadras de la estación del tren eléctrico; ideal para pareja con 1 hijo.",
                        4.9,
                        "https://images.unsplash.com/photo-1554995207-c18c203602cb?auto=format&fit=crop&w=800&q=80",
                        -11.9888, -76.9965
                ));

                inmuebleRepo.save(new Inmueble(
                        "Estudio Ejecutivo en Zárate",
                        "Alquiler Temporal",
                        "Zárate",
                        "Jr. Los Chasquis cdra. 4, cerca a Mall Aventura SJL",
                        650.00, 650.00, 40, 1,
                        "Carlos Mendoza Quispe",
                        "Partida Registral SUNARP",
                        "SUNARP-P11048299",
                        "PROPIETARIO VERIFICADO",
                        "Pareja o persona sola", 0,
                        true, "Solo Gatos", 1,
                        "Espacio práctico y seguro cerca a zona comercial; para persona sola o pareja.",
                        4.9,
                        "https://images.unsplash.com/photo-1505691938895-1758d7feb511?auto=format&fit=crop&w=800&q=80",
                        -12.0185, -77.0010
                ));

                inmuebleRepo.save(new Inmueble(
                        "Departamento Vista Parque en Las Flores",
                        "Alquiler",
                        "Las Flores",
                        "Urb. Las Flores Paradero 12, frente a Parque Los Pinos, SJL",
                        880.00, 880.00, 62, 2,
                        "Miguel Ángel Huerta",
                        "Partida Registral SUNARP",
                        "SUNARP-P11602314",
                        "PROPIETARIO VERIFICADO",
                        "Familia con hijos, pareja o persona sola", 2,
                        true, "Solo Perros", 1,
                        "Salida directa a parque vecinal; ambiente familiar para pareja con hijos y 1 mascota.",
                        4.8,
                        "https://images.unsplash.com/photo-1494526585095-c41746248156?auto=format&fit=crop&w=800&q=80",
                        -12.0040, -77.0032
                ));

                inmuebleRepo.save(new Inmueble(
                        "Minidepartamento en Canto Grande",
                        "Alquiler Temporal",
                        "Canto Grande",
                        "Av. Canto Grande Paradero 6, cerca a mercado zonal, SJL",
                        580.00, 580.00, 38, 1,
                        "Rosa Elena Vargas (Apoderada)",
                        "Carta Poder Legalizada + Recibo Sedapal",
                        "NOTARIA-SJL-CP8901",
                        "REPRESENTANTE AUTORIZADO",
                        "Pareja o persona sola", 1,
                        false, "Sin mascotas", 0,
                        "Tercer piso iluminado y ventilado; ideal para pareja joven o pareja con 1 bebé.",
                        4.7,
                        "https://images.unsplash.com/photo-1513694203232-719a280e022f?auto=format&fit=crop&w=800&q=80",
                        -11.9780, -76.9990
                ));

                inmuebleRepo.save(new Inmueble(
                        "Casa Familiar con Jardín en Bayóvar",
                        "Alquiler",
                        "Bayóvar",
                        "Sector 2 de Bayóvar, a 4 cuadras de Av. Wiesse, SJL",
                        1680.00, 1680.00, 130, 4,
                        "Fernando Alarcón Medina",
                        "Partida Registral SUNARP",
                        "SUNARP-P11940511",
                        "PROPIETARIO VERIFICADO",
                        "Familia con hijos, pareja o persona sola", 4,
                        true, "Perros y Gatos", 3,
                        "Jardín interior cercado y 4 dormitorios; ideal para familia grande con hijos y mascotas.",
                        5.0,
                        "https://images.unsplash.com/photo-1580587771525-78b9dba3b914?auto=format&fit=crop&w=800&q=80",
                        -11.9555, -76.9840
                ));

                inmuebleRepo.save(new Inmueble(
                        "Departamento Dúplex en Campoy",
                        "Alquiler",
                        "Campoy",
                        "Urb. San Pedro de Campoy Etapa 2, SJL",
                        1320.00, 1320.00, 96, 3,
                        "Valeria Montes (Apoderada)",
                        "Carta Poder Legalizada + Recibo Enel",
                        "NOTARIA-SJL-CP9312",
                        "REPRESENTANTE AUTORIZADO",
                        "Familia con hijos, pareja o persona sola", 3,
                        true, "Perros y Gatos", 2,
                        "Dúplex familiar con terraza privada cercada y vigilancia permanente en la cuadra.",
                        4.9,
                        "https://images.unsplash.com/photo-1567767292278-a4f21aa2d36e?auto=format&fit=crop&w=800&q=80",
                        -12.0168, -76.9655
                ));

                inmuebleRepo.save(new Inmueble(
                        "Departamento Amplio en San Carlos",
                        "Alquiler",
                        "San Carlos",
                        "Av. Los Tusílagos Oeste cdra. 5, Urb. San Carlos, SJL",
                        1180.00, 1180.00, 82, 3,
                        "Raúl Jiménez Castro",
                        "Hoja Resumen PU Municipal + DNI",
                        "HR-PU-SJL-2026-144",
                        "PENDIENTE DE VALIDACIÓN",
                        "Familia con hijos, pareja o persona sola", 3,
                        true, "Perros y Gatos", 2,
                        "Cerca a colegios, parques de Los Tusílagos y centros comerciales.",
                        4.6,
                        "https://images.unsplash.com/photo-1507089947368-19c1da9775ae?auto=format&fit=crop&w=800&q=80",
                        -11.9920, -77.0018
                ));

                inmuebleRepo.save(new Inmueble(
                        "Departamento en Urb. Mangomarca",
                        "Alquiler",
                        "Mangomarca",
                        "Av. Santuario cdra. 12, cerca a Loma de Mangomarca, SJL",
                        900.00, 900.00, 65, 2,
                        "Patricia Robles Inca",
                        "Partida Registral SUNARP",
                        "SUNARP-P11750328",
                        "PROPIETARIO VERIFICADO",
                        "Familia con hijos, pareja o persona sola", 2,
                        true, "Perros y Gatos", 1,
                        "Ambiente residencial y silencioso; ideal para pareja con hijos y hasta 1 mascota.",
                        4.9,
                        "https://images.unsplash.com/photo-1486304873000-235643847519?auto=format&fit=crop&w=800&q=80",
                        -12.0145, -76.9788
                ));

                citaRepo.save(new CitaVisita(
                        inm3.getIdInmueble(),
                        "Departamento en Urb. Zárate",
                        "Av. Gran Chimú cdra. 8, Urb. Zárate, SJL",
                        "Andrea Salazar Quispe",
                        "74125896",
                        "987654321",
                        "andrea@correo.pe",
                        "Pareja: Sí | Hijos: Sí (1) | Mascotas: Sí (1)",
                        "Sábado 10:30 AM - 11:15 AM",
                        "CONFIRMADA SIN CRUCE"
                ));

                citaRepo.save(new CitaVisita(
                        inm1.getIdInmueble(),
                        "Departamento Familiar en Bayóvar",
                        "Av. Fernando Wiesse cdra. 32, a 2 cuadras de Estación Bayóvar, SJL",
                        "Luis Alberto Ramos",
                        "71894520",
                        "994512368",
                        "luis@correo.pe",
                        "Pareja: Sí | Hijos: Sí (2) | Mascotas: Sí (1)",
                        "Domingo 11:00 AM - 11:45 AM",
                        "CONFIRMADA SIN CRUCE"
                ));

                resenaRepo.save(new ResenaVerificada(
                        inm3.getIdInmueble(),
                        "Departamento en Urb. Zárate",
                        "Andrea Salazar Quispe (Inquilina Verificada)",
                        "ARR-SJL-2026-0041",
                        5, 5, 5, 5, 4, 5,
                        "Excelente trato del propietario Carlos en Zárate. Departamento muy cómodo para mi familia y respetó todos los acuerdos del contrato."
                ));

                resenaRepo.save(new ResenaVerificada(
                        inm5.getIdInmueble(),
                        "Casa Familiar en Las Flores",
                        "Marco Antonio Ríos (Inquilino Verificado)",
                        "ARR-SJL-2026-0058",
                        5, 5, 5, 5, 5, 5,
                        "La casa en Las Flores es amplia y segura para vivir con mis hijos. Vecindario tranquilo y propietario muy atento."
                ));
            } else {
                inmuebleRepo.findAll().forEach(inm -> {
                    boolean modificado = false;
                    if (inm.getPerfilFamiliar() == null || inm.getPerfilFamiliar().isEmpty()) {
                        if (inm.getHabitaciones() != null && inm.getHabitaciones() == 1) {
                            inm.setPerfilFamiliar("Pareja o persona sola");
                        } else {
                            inm.setPerfilFamiliar("Familia con hijos, pareja o persona sola");
                        }
                        modificado = true;
                    }
                    if (inm.getCantidadMaxHijos() == null) {
                        int habs = inm.getHabitaciones() != null ? inm.getHabitaciones() : 2;
                        inm.setCantidadMaxHijos(habs <= 1 ? 0 : habs);
                        modificado = true;
                    }
                    if (inm.getCantidadMaxMascotas() == null) {
                        inm.setCantidadMaxMascotas(1);
                        modificado = true;
                    }
                    if (modificado) {
                        inmuebleRepo.save(inm);
                    }
                });

                citaRepo.findAll().forEach(cita -> {
                    boolean modCita = false;
                    if (cita.getDetalleMascotaInquilino() != null && cita.getDetalleMascotaInquilino().contains("kg")) {
                        cita.setDetalleMascotaInquilino("Pareja: Sí | Hijos: Sí (1) | Mascotas: Sí (1)");
                        modCita = true;
                    }
                    if ((cita.getDireccionInmueble() == null || cita.getDireccionInmueble().isEmpty()) && cita.getIdInmueble() != null) {
                        inmuebleRepo.findById(cita.getIdInmueble()).ifPresent(inm ->
                                cita.setDireccionInmueble(inm.getDireccionReferencia() + " — " + inm.getZonaSjl() + ", SJL"));
                        modCita = true;
                    }
                    if ((cita.getCorreoInquilino() == null || cita.getCorreoInquilino().isEmpty())
                            && cita.getNombreInquilino() != null && cita.getNombreInquilino().toLowerCase().contains("andrea")) {
                        cita.setCorreoInquilino("andrea@correo.pe");
                        modCita = true;
                    }
                    if (modCita) {
                        citaRepo.save(cita);
                    }
                });
            }
        };
    }
}
