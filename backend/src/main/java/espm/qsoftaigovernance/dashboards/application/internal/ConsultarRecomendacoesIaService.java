package espm.qsoftaigovernance.dashboards.application.internal;

import espm.qsoftaigovernance.dashboards.application.ConsultarRecomendacoesIaUseCase;
import espm.qsoftaigovernance.dashboards.application.spi.PerfisIaRepository;
import espm.qsoftaigovernance.dashboards.application.spi.RecomendacoesIaRepository;
import espm.qsoftaigovernance.dashboards.application.spi.RecomendacoesIaRepository.Escopo;
import espm.qsoftaigovernance.dashboards.application.spi.RecomendacoesIaRepository.Snapshot;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.AuditarConsultaPrivilegiadaUseCase;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase.ContextoMetricas;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.MODEL_VERSION;
import static espm.qsoftaigovernance.dashboards.application.internal.PublicarRecomendacoesIaLote.EMPRESA_DEMO;

@Service
@Transactional(readOnly = true)
public class ConsultarRecomendacoesIaService implements ConsultarRecomendacoesIaUseCase {
    private final RecomendacoesIaRepository repositorio;
    private final PerfisIaRepository perfis;
    private final EscopoEmpresaUseCase escopo;
    private final AuditarConsultaPrivilegiadaUseCase auditoria;
    private final Environment ambiente;
    private final Clock clock;

    public ConsultarRecomendacoesIaService(RecomendacoesIaRepository repositorio, PerfisIaRepository perfis,
                                          EscopoEmpresaUseCase escopo, AuditarConsultaPrivilegiadaUseCase auditoria,
                                          Environment ambiente, Clock clock) {
        this.repositorio = repositorio;
        this.perfis = perfis;
        this.escopo = escopo;
        this.auditoria = auditoria;
        this.ambiente = ambiente;
        this.clock = clock;
    }

    @Override
    public Resultado consultar(String empresa, LocalDate periodo, boolean pessoal) {
        var contexto = escopo.exigirConsultaMetricas(empresa);
        if (pessoal != (contexto.funcionarioId() != null)) throw new AcessoEmpresaNegadoException();
        if (contexto.usuarioIdAuditoria() != null) {
            auditoria.registrarPermitido(contexto.usuarioIdAuditoria(), null, empresa, "ai-recommendation-platform-admin-scope");
        }
        if (!EMPRESA_DEMO.equals(empresa) || !ambiente.matchesProfiles("homologacao")) return indisponivel(contexto);
        var alvo = Alvo.de(empresa, contexto);
        return repositorio.consultar(empresa, periodo, alvo.escopo(), alvo.id())
                .map(snapshot -> revalidar(empresa, periodo, contexto, snapshot))
                .orElseGet(() -> indisponivel(contexto));
    }

    private Resultado revalidar(String empresa, LocalDate periodo, ContextoMetricas contexto, Snapshot snapshot) {
        var mlValido = perfilVigente(empresa, periodo, contexto, snapshot);
        var acoes = snapshot.acoes().stream()
                .filter(acao -> acao.origem() != Origem.ML || mlValido)
                .filter(acao -> politicaPermite(empresa, contexto, snapshot, acao))
                .toList();
        var estado = !mlValido ? EstadoMl.INDISPONIVEL
                : acoes.stream().noneMatch(acao -> acao.origem() == Origem.ML)
                  ? EstadoMl.SEM_ACAO_ELEGIVEL : EstadoMl.DISPONIVEL;
        return new Resultado(contexto.funcionarioId(), contexto.departamentoId(), estado, snapshot.estadoFinOps(),
                CatalogoRecomendacoesPiloto.ordenar(acoes));
    }

    private boolean perfilVigente(String empresa, LocalDate periodo, ContextoMetricas contexto, Snapshot snapshot) {
        if (snapshot.estado() == EstadoMl.INDISPONIVEL) return false;
        if (snapshot.acoes().stream().anyMatch(acao -> acao.origem() == Origem.ML
                && !MODEL_VERSION.equals(acao.modelVersion()))) return false;
        if (contexto.funcionarioId() != null) {
            var perfil = perfis.consultar(empresa, contexto.funcionarioId(), periodo).orElse(null);
            return CatalogoRecomendacoesPiloto.elegivel(perfil) && snapshot.acoes().stream()
                    .allMatch(acao -> perfil.profileId().equals(acao.profileId()));
        }
        var grupos = ConsultarPerfisIaService.distribuir(perfis.agrupar(empresa, contexto.departamentoId(), periodo));
        return snapshot.grupos().equals(grupos);
    }

    private boolean politicaPermite(String empresa, ContextoMetricas contexto, Snapshot snapshot, Acao acao) {
        if (!CatalogoRecomendacoesPiloto.EXPLORAR.equals(acao.regraId())
                && !CatalogoRecomendacoesPiloto.ADOCAO.equals(acao.regraId())) return true;
        var departamento = contexto.departamentoPermitidoId();
        return Objects.equals(departamento, snapshot.departamento())
                && repositorio.catalogoAprovado(empresa, departamento, LocalDate.now(clock));
    }

    private static Resultado indisponivel(ContextoMetricas contexto) {
        return new Resultado(contexto.funcionarioId(), contexto.departamentoId(), EstadoMl.INDISPONIVEL, null, List.of());
    }

    private record Alvo(Escopo escopo, String id) {
        static Alvo de(String empresa, ContextoMetricas contexto) {
            if (contexto.funcionarioId() != null) return new Alvo(Escopo.PESSOAL, contexto.funcionarioId());
            if (contexto.departamentoId() != null) return new Alvo(Escopo.DEPARTAMENTO, contexto.departamentoId());
            return new Alvo(Escopo.EMPRESA, empresa);
        }
    }
}
