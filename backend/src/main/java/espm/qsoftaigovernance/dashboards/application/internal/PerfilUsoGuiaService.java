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
        var perfilId = idElegivel(atual);
        var idAnterior = idElegivel(anterior);
        var catalogo = catalogo(empresa);
        var sugestoes = sugestoes(perfilId, catalogo);
        return new Guia(periodo, statusPerfil(atual, perfilId), perfilId,
                nomePerfil(perfilId), versaoModelo(perfilId), idAnterior,
                comparar(perfilId, idAnterior), List.copyOf(sugestoes));
    }

    private Map<String, AprendizadoUseCase.Tecnica> catalogo(String empresa) {
        return aprendizado.consultar(empresa, Tela.PAINEL_COLABORADOR).catalogo().stream()
                .collect(Collectors.toMap(AprendizadoUseCase.Tecnica::codigoTecnica,
                        Function.identity(), (primeiro, ignorado) -> primeiro));
    }

    private static List<Sugestao> sugestoes(String perfilId, Map<String, AprendizadoUseCase.Tecnica> catalogo) {
        var sugestoes = new ArrayList<Sugestao>();
        if (perfilId == null) {
            adicionarSeDisponivel(sugestoes, catalogo, "ML-P04",
                    "Sem perfil publicado nesta janela, esta lição geral ensina a explicitar objetivo e contexto no pedido.",
                    Base.SEM_PERFIL, VERSAO_REGRA_GERAL, null);
            return sugestoes;
        }

        var codigo = LICAO_POR_PERFIL.getOrDefault(perfilId, "ML-P04");
        var justificativa = "O perfil descreve pedidos " + (perfilId.startsWith("E") ? "mais longos" : "mais curtos")
                + ". Esta lição apresenta uma técnica opcional para estruturar o pedido; o perfil não indica erro nem falta de habilidade. "
                + "O eixo de dias descreve frequência e não é usado para presumir uma necessidade.";
        adicionarSeDisponivel(sugestoes, catalogo, codigo, justificativa, Base.MODELO_ML,
                VERSAO_REGRA_PERFIL, "profile_id");
        return sugestoes;
    }

    private static String statusPerfil(ConsultarPerfisIaUseCase.Inferencia atual, String perfilId) {
        if (perfilId != null) return "PUBLICADO";
        return atual == null ? "SEM_PUBLICACAO" : atual.profileStatus();
    }

    private static String nomePerfil(String perfilId) {
        return perfilId == null ? null : ConsultarPerfisIaUseCase.nomeDoPerfil(perfilId);
    }

    private static String versaoModelo(String perfilId) {
        return perfilId == null ? null : ConsultarPerfisIaUseCase.MODEL_VERSION;
    }

    private static String comparar(String atual, String anterior) {
        if (atual == null || anterior == null) return "SEM_COMPARACAO";
        return atual.equals(anterior) ? "MANTEVE_PERFIL" : "PERFIL_ALTERADO";
    }

    private static String idElegivel(ConsultarPerfisIaUseCase.Inferencia perfil) {
        return elegivel(perfil) ? perfil.profileId() : null;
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
