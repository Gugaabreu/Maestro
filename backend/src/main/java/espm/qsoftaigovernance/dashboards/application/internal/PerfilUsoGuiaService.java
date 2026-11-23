package espm.qsoftaigovernance.dashboards.application.internal;

import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase;
import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase.Tela;
import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase;
import espm.qsoftaigovernance.dashboards.application.PerfilUsoGuiaUseCase;
import espm.qsoftaigovernance.dashboards.application.spi.PerfisIaRepository;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PerfilUsoGuiaService implements PerfilUsoGuiaUseCase {
    private static final String VERSAO_REGRA_PERFIL = "SUI-402-PERFIL-1.0";
    private static final String VERSAO_REGRA_GERAL = "SUI-402-GERAL-1.0";
    private static final Map<String, String> LICAO_POR_PERFIL = Map.of(
            "ER", "ML-P05", "EL", "ML-P05", "BR", "ML-P04", "BL", "ML-P04");
    private final PerfisIaRepository perfis;
    private final EscopoEmpresaUseCase escopo;
    private final AprendizadoUseCase aprendizado;

    public PerfilUsoGuiaService(PerfisIaRepository perfis, EscopoEmpresaUseCase escopo,
                                AprendizadoUseCase aprendizado) {
        this.perfis = perfis;
        this.escopo = escopo;
        this.aprendizado = aprendizado;
    }

    @Override
    @Transactional(readOnly = true)
    public Guia consultarPessoal(String empresa, LocalDate periodo) {
        var identidade = escopo.exigirConsultaUsoPessoal(empresa);
        var atual = perfis.consultar(empresa, identidade.funcionarioId(), periodo).orElse(null);
        var anterior = perfis.consultar(empresa, identidade.funcionarioId(), periodo.minusMonths(1)).orElse(null);
        var perfilElegivel = elegivel(atual);
        var perfilAnteriorElegivel = elegivel(anterior);
        var id = perfilElegivel ? atual.profileId() : null;
        var idAnterior = perfilAnteriorElegivel ? anterior.profileId() : null;
        var comparacao = id == null || idAnterior == null ? "SEM_COMPARACAO"
                : id.equals(idAnterior) ? "MANTEVE_PERFIL" : "PERFIL_ALTERADO";
        var catalogo = aprendizado.consultar(empresa, Tela.PAINEL_COLABORADOR).catalogo().stream()
                .collect(Collectors.toMap(AprendizadoUseCase.Tecnica::codigoTecnica,
                        Function.identity(), (primeiro, ignorado) -> primeiro));
        var sugestoes = new ArrayList<Sugestao>();
        if (!perfilElegivel) {
            adicionarSeDisponivel(sugestoes, catalogo, "ML-P04",
                    "Sem perfil publicado nesta janela, esta lição geral ensina a explicitar objetivo e contexto no pedido.",
                    Base.SEM_PERFIL, VERSAO_REGRA_GERAL, null);
        } else {
            var codigo = LICAO_POR_PERFIL.getOrDefault(id, "ML-P04");
            var justificativa = "O perfil descreve pedidos " + (id.startsWith("E") ? "mais longos" : "mais curtos")
                    + ". Esta lição apresenta uma técnica opcional para estruturar o pedido; o perfil não indica erro nem falta de habilidade. "
                    + "O eixo de dias descreve frequência e não é usado para presumir uma necessidade.";
            adicionarSeDisponivel(sugestoes, catalogo, codigo, justificativa, Base.MODELO_ML,
                    VERSAO_REGRA_PERFIL, "profile_id");
        }
        return new Guia(periodo, perfilElegivel ? "PUBLICADO" : atual == null ? "SEM_PUBLICACAO" : atual.profileStatus(),
                id, perfilElegivel ? ConsultarPerfisIaUseCase.nomeDoPerfil(id) : null,
                perfilElegivel ? ConsultarPerfisIaUseCase.MODEL_VERSION : null, idAnterior,
                comparacao, List.copyOf(sugestoes));
    }

    private static boolean elegivel(ConsultarPerfisIaUseCase.Inferencia perfil) {
        return perfil != null && "ELIGIBLE".equals(perfil.profileStatus())
                && "FIVE_OR_MORE_REQUESTS".equals(perfil.usageEvidenceBand()) && perfil.profileId() != null;
    }

    private static void adicionarSeDisponivel(List<Sugestao> destino,
            Map<String, AprendizadoUseCase.Tecnica> catalogo, String codigo, String motivo,
            Base base, String versaoRegra, String evidencia) {
        var tecnica = catalogo.get(codigo);
        if (tecnica != null) {
            var origemResposta = base == Base.SEM_PERFIL ? Origem.ORIENTACAO_GERAL : Origem.REGRA_CATALOGO;
            destino.add(new Sugestao(codigo, tecnica.titulo(), motivo, origemResposta, base, versaoRegra, evidencia));
        }
    }
}
