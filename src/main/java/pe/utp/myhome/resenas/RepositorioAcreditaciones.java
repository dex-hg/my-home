package pe.utp.myhome.resenas;

import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RepositorioAcreditaciones extends JpaRepository<AcreditacionResena, Long> {
    @Query("select count(a) > 0 from AcreditacionResena a where a.idInmueble = :inmueble and a.idInquilino = :inquilino and a.codigoContrato = :codigo")
    boolean existe(@Param("inmueble") Long inmueble, @Param("inquilino") Long inquilino, @Param("codigo") String codigo);

    @Query("""
            select distinct a.idInmueble from AcreditacionResena a where a.idInquilino = :inquilino
              and not exists (select r.idResena from ResenaVerificada r where r.idInmueble = a.idInmueble
                  and r.idAutor = a.idInquilino and r.codigoContratoCerrado = a.codigoContrato)
            """)
    Set<Long> inmueblesDisponibles(@Param("inquilino") Long inquilino);
}
