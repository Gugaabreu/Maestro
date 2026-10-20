package espm.qsoftaigovernance.identidade.infrastructure.persistence;

import espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.ResultadoEvento;
import espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.TipoEvento;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface EventoAutenticacaoSpringDataRepository
        extends JpaRepository<EventoAutenticacaoJpaEntity, UUID> {

    @Query("""
            SELECT evento
            FROM EventoAutenticacaoJpaEntity evento
            WHERE (:tenantId IS NULL OR evento.tenantId = :tenantId OR evento.empresaAlvoId = :tenantId)
              AND (:usuarioId IS NULL OR evento.usuarioId = :usuarioId)
              AND (:tipo IS NULL OR evento.tipo = :tipo)
              AND (:resultado IS NULL OR evento.resultado = :resultado)
            ORDER BY evento.ocorridoEm DESC, evento.id DESC
            """)
    Page<EventoAutenticacaoJpaEntity> consultar(
            @Param("tenantId") String tenantId,
            @Param("usuarioId") String usuarioId,
            @Param("tipo") TipoEvento tipo,
            @Param("resultado") ResultadoEvento resultado,
            Pageable pageable
    );
}
