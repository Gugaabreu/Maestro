package espm.qsoftaigovernance.gatewayia.application;

import espm.qsoftaigovernance.gatewayia.domain.MetadadoUsoIa.CategoriaRisco;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa;
import espm.qsoftaigovernance.gatewayia.domain.SolicitacaoIa;

/** Ponto de entrada do gateway para geração de uma resposta de IA. */
public interface GerarRespostaIaUseCase {

    RespostaIa gerar(ContextoUsoIa contexto, SolicitacaoIa solicitacao);

    /** Geração de baixo risco com resposta em objeto JSON para consumidores de outros módulos. */
    default ResultadoTexto gerarJson(GeracaoJson comando) {
        var contexto = new ContextoUsoIa(comando.tenantId(), comando.usuarioId(), CategoriaRisco.BAIXO);
        var solicitacao = new SolicitacaoIa(
                comando.ferramentaId(), comando.modeloId(), comando.modelo(),
                comando.entrada(), comando.maximoTokensSaida(), true);
        var resposta = gerar(contexto, solicitacao);
        return new ResultadoTexto(resposta.modelo(), resposta.resultado() == RespostaIa.Resultado.CONCLUIDA,
                resposta.texto());
    }

    record GeracaoJson(
            String tenantId,
            String usuarioId,
            String ferramentaId,
            String modeloId,
            String modelo,
            String entrada,
            int maximoTokensSaida
    ) {}

    record ResultadoTexto(String modelo, boolean concluida, String texto) {}
}
