package pe.utp.myhome.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import pe.utp.myhome.model.CitaVisita;

@Repository
public interface CitaVisitaRepository extends JpaRepository<CitaVisita, Long> {
}
