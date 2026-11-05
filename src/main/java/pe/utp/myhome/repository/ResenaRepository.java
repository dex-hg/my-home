package pe.utp.myhome.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import pe.utp.myhome.model.ResenaVerificada;

@Repository
public interface ResenaRepository extends JpaRepository<ResenaVerificada, Long> {
}
