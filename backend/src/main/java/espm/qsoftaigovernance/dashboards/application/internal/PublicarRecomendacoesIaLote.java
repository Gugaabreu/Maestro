package espm.qsoftaigovernance.dashboards.application.internal;

import espm.qsoftaigovernance.dashboards.application.spi.PerfisIaRepository;
import espm.qsoftaigovernance.dashboards.application.spi.RecomendacoesIaRepository;
import espm.qsoftaigovernance.dashboards.application.spi.RecomendacoesIaRepository.Escopo;
import espm.qsoftaigovernance.dashboards.application.spi.RecomendacoesIaRepository.Item;
import espm.qsoftaigovernance.metricas.application.ConsultarEvidenciaFinOpsLote;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PublicarRecomendacoesIaLote {
    static final String EMPRESA_DEMO = "C01";
    private final PerfisIaRepository perfis;
    private final RecomendacoesIaRepository repositorio;
    private final ConsultarEvidenciaFinOpsLote finops;
    private final Environment ambiente;
    private final Clock clock;

    public PublicarRecomendacoesIaLote(PerfisIaRepository perfis, RecomendacoesIaRepository repositorio,
                                      ConsultarEvidenciaFinOpsLote finops, Environment ambiente, Clock clock) {
        this.perfis = perfis;
        this.repositorio = repositorio;
        this.finops = finops;
        this.ambiente = ambiente;
        this.clock = clock;
    }

    @Transactional
    public int publicar(LocalDate periodo) {
        var hoje = LocalDate.now(clock);
        if (!ambiente.matchesProfiles("homologacao") || !repositorio.bloquearTenantDemo(EMPRESA_DEMO)) {
            throw new IllegalStateException("A publicação do piloto exige a homologação sintética de C01.");
        }
        if (periodo.getYear() < 1 || periodo.getDayOfMonth() != 1 || !periodo.isBefore(hoje.withDayOfMonth(1))) {
            throw new IllegalArgumentException("Informe o primeiro dia de um mês completo.");
        }
        var itens = new ArrayList<Item>();
        var catalogos = new HashMap<String, Boolean>();
        for (var alvo : repositorio.colaboradores(EMPRESA_DEMO, periodo)) {
            var perfil = perfis.consultar(EMPRESA_DEMO, alvo.empregado(), periodo).orElse(null);
            var catalogo = catalogos.computeIfAbsent(alvo.departamento(),
                    depto -> repositorio.catalogoAprovado(EMPRESA_DEMO, depto, hoje));
            itens.add(new Item(Escopo.PESSOAL, alvo.empregado(),
                    CatalogoRecomendacoesPiloto.pessoal(alvo.departamento(), perfil, catalogo)));
        }
        for (var departamento : repositorio.departamentos(EMPRESA_DEMO)) {
            var grupos = ConsultarPerfisIaService.distribuir(perfis.agrupar(EMPRESA_DEMO, departamento, periodo));
            var catalogo = catalogos.computeIfAbsent(departamento,
                    depto -> repositorio.catalogoAprovado(EMPRESA_DEMO, depto, hoje));
            itens.add(new Item(Escopo.DEPARTAMENTO, departamento,
                    CatalogoRecomendacoesPiloto.agregado(departamento, grupos, catalogo, null)));
        }
        var grupos = ConsultarPerfisIaService.distribuir(perfis.agrupar(EMPRESA_DEMO, null, periodo));
        var catalogo = repositorio.catalogoAprovado(EMPRESA_DEMO, null, hoje);
        var custo = finops.consultarCustoSemModeloC01(periodo);
        itens.add(new Item(Escopo.EMPRESA, EMPRESA_DEMO, CatalogoRecomendacoesPiloto.agregado(null, grupos, catalogo, custo)));
        return repositorio.publicar(EMPRESA_DEMO, periodo, clock.instant(), itens);
    }
}
