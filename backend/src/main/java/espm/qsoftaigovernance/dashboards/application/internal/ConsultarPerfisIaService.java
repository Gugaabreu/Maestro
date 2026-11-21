package espm.qsoftaigovernance.dashboards.application.internal;

import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase;
import espm.qsoftaigovernance.dashboards.application.spi.PerfisIaRepository;
import espm.qsoftaigovernance.dashboards.application.spi.PerfisIaRepository.Contagem;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.AuditarConsultaPrivilegiadaUseCase;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.List;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ConsultarPerfisIaService implements ConsultarPerfisIaUseCase {
    private static final String DEMO_COMPANY = "C01";
    private static final int AMOSTRA_MINIMA = 30;
    private final PerfisIaRepository repository;
    private final EscopoEmpresaUseCase escopo;
    private final AuditarConsultaPrivilegiadaUseCase auditoria;
    private final Environment ambiente;

    public ConsultarPerfisIaService(PerfisIaRepository repository, EscopoEmpresaUseCase escopo,
                                  AuditarConsultaPrivilegiadaUseCase auditoria, Environment ambiente) {
        this.repository = repository;
        this.escopo = escopo;
        this.auditoria = auditoria;
        this.ambiente = ambiente;
    }

    @Override
    public Pessoal consultarProprio(String empresa, LocalDate periodo) {
        var contexto = escopo.exigirConsultaMetricas(empresa);
        if (contexto.funcionarioId() == null) throw new AcessoEmpresaNegadoException();
        var colaborador = contexto.funcionarioId();
        var resultado = demonstracaoAtiva(empresa)
                ? repository.consultar(empresa, colaborador, periodo).orElse(null) : null;
        return new Pessoal(colaborador, resultado);
    }

    @Override
    public Agregado consultarDistribuicao(String empresa, LocalDate periodo) {
        var contexto = escopo.exigirConsultaMetricas(empresa);
        if (contexto.funcionarioId() != null) throw new AcessoEmpresaNegadoException();
        var departamento = contexto.departamentoId();
        var demonstracao = demonstracaoAtiva(empresa);
        var contagens = demonstracao
                ? repository.agrupar(empresa, departamento, periodo) : List.<Contagem>of();
        var distribuicao = demonstracao ? distribuir(contagens) : null;
        var maioria = departamento == null || !demonstracao ? null : perfilPredominante(contagens);
        if (contexto.usuarioIdAuditoria() != null) {
            auditoria.registrarPermitido(contexto.usuarioIdAuditoria(), null, empresa, "ai-profile-platform-admin-scope");
        }
        return new Agregado(departamento, distribuicao, maioria);
    }

    private boolean demonstracaoAtiva(String empresa) {
        return DEMO_COMPANY.equals(empresa) && ambiente.matchesProfiles("homologacao");
    }

    static List<Grupo> distribuir(List<Contagem> contagens) {
        return distribuir(contagens, ConsultarPerfisIaUseCase.MODEL_VERSION);
    }

    static List<Grupo> distribuir(List<Contagem> contagens, String modelVersion) {
        if (contagens.isEmpty()) return null;
        var perfis = ConsultarPerfisIaUseCase.perfisPublicados(modelVersion);
        long elegiveis = perfis.stream().mapToLong(perfil -> contar(contagens, perfil)).sum();
        if (elegiveis < AMOSTRA_MINIMA) {
            return List.of(new Grupo("INSUFFICIENT_COMPANY_SAMPLE_SUPPRESS_DISTRIBUTION", null, null, null, null));
        }
        var total = elegiveis;
        return perfis.stream().map(perfil -> grupo(perfil, total, contar(contagens, perfil))).toList();
    }

    static Maioria perfilPredominante(List<Contagem> contagens) {
        return perfilPredominante(contagens, ConsultarPerfisIaUseCase.MODEL_VERSION);
    }

    static Maioria perfilPredominante(List<Contagem> contagens, String modelVersion) {
        if (contagens.isEmpty()) return null;
        var perfis = ConsultarPerfisIaUseCase.perfisPublicados(modelVersion);
        long elegiveis = perfis.stream().mapToLong(perfil -> contar(contagens, perfil)).sum();
        if (elegiveis == 0) return new Maioria("SEM_PERFIS_ELEGIVEIS", null, null, null, null, null, null, null);
        long maior = perfis.stream().mapToLong(perfil -> contar(contagens, perfil)).max().orElse(0);
        var lideres = perfis.stream().filter(perfil -> contar(contagens, perfil) == maior).toList();
        if (lideres.size() != 1) return new Maioria("EMPATE", null, null, null, null, null, null, null);
        var participacao = BigDecimal.valueOf(maior).divide(BigDecimal.valueOf(elegiveis), MathContext.DECIMAL64);
        return CatalogoRecomendacoesPiloto.orientacaoMaioria(lideres.getFirst(), participacao, maior, elegiveis);
    }

    private static long contar(List<Contagem> contagens, String perfil) {
        return contagens.stream().filter(item -> perfil.equals(item.profileId()))
                .mapToLong(Contagem::quantidade).sum();
    }

    private static Grupo grupo(String perfil, long elegiveis, long quantidade) {
        var participacao = BigDecimal.valueOf(quantidade).divide(BigDecimal.valueOf(elegiveis), MathContext.DECIMAL64);
        return new Grupo("OK_FOR_DESCRIPTIVE_COMPANY_DISTRIBUTION", perfil, elegiveis, quantidade, participacao);
    }
}
