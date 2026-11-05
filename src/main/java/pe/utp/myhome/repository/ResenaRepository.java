package pe.utp.myhome.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.utp.myhome.model.ResenaVerificada;

public interface ResenaRepository extends JpaRepository<ResenaVerificada, Long> {
    @Query("select r from ResenaVerificada r where r.visible = true and r.idAutor is not null order by r.idResena desc")
    List<ResenaVerificada> listarPublicadas();

    @Query("select avg(r.promedioSeisCriterios) from ResenaVerificada r where r.idInmueble = :inmueble and r.visible = true and r.idAutor is not null")
    Double calcularPromedio(@Param("inmueble") Long inmueble);

    @Query("select count(r) > 0 from ResenaVerificada r where r.idInmueble = :inmueble and r.idAutor = :autor and r.codigoContratoCerrado = :codigo")
    boolean existeOpinion(@Param("inmueble") Long inmueble, @Param("autor") Long autor, @Param("codigo") String codigo);
}
