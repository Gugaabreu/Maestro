package espm.qsoftaigovernance.organizacao.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ColaboradorSpringDataRepository extends JpaRepository<ColaboradorJpaEntity, String> {

    Optional<ColaboradorJpaEntity> findByIdAndEmpresa_Id(String id, String empresaId);

}
