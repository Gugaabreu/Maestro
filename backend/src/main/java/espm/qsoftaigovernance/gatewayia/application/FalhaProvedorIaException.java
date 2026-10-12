package espm.qsoftaigovernance.gatewayia.application;

import java.util.Objects;
import java.util.Map;

/** Erro normalizado que evita propagar mensagens e tipos específicos do fornecedor. */
public class FalhaProvedorIaException extends RuntimeException {

    private static final Map<Tipo, String> MENSAGENS = Map.ofEntries(
            Map.entry(Tipo.CONFIGURACAO, "O provedor de IA não está configurado"),
            Map.entry(Tipo.AUTENTICACAO, "O provedor de IA rejeitou a autenticação"),
            Map.entry(Tipo.ACESSO_NEGADO, "O provedor de IA negou o acesso"),
            Map.entry(Tipo.REQUISICAO_INVALIDA, "A solicitação de IA é inválida"),
            Map.entry(Tipo.LIMITE, "O limite do provedor de IA foi atingido"),
            Map.entry(Tipo.INDISPONIVEL, "O provedor de IA está indisponível"),
            Map.entry(Tipo.TEMPO_ESGOTADO, "O provedor de IA excedeu o tempo limite"),
            Map.entry(Tipo.CIRCUITO_ABERTO, "O provedor de IA está temporariamente indisponível"),
            Map.entry(Tipo.PROCESSAMENTO_FALHOU, "O provedor de IA não concluiu o processamento"),
            Map.entry(Tipo.PROCESSAMENTO_CANCELADO, "O processamento da solicitação de IA foi cancelado"),
            Map.entry(Tipo.RESPOSTA_INVALIDA, "O provedor de IA retornou uma resposta inválida")
    );

    private final Tipo tipo;
    private final boolean temporaria;
    private final String codigoExterno;
    private final String requisicaoExternaId;

    public FalhaProvedorIaException(Tipo tipo, boolean temporaria, String codigoExterno) {
        this(tipo, temporaria, codigoExterno, null, null);
    }

    public FalhaProvedorIaException(Tipo tipo, boolean temporaria, String codigoExterno, Throwable causa) {
        this(tipo, temporaria, codigoExterno, null, causa);
    }

    public FalhaProvedorIaException(
            Tipo tipo,
            boolean temporaria,
            String codigoExterno,
            String requisicaoExternaId,
            Throwable causa
    ) {
        super(mensagemSegura(tipo), causa);
        this.tipo = Objects.requireNonNull(tipo, "O tipo da falha é obrigatório");
        this.temporaria = temporaria;
        this.codigoExterno = codigoExterno;
        this.requisicaoExternaId = requisicaoExternaId;
    }

    public Tipo tipo() {
        return tipo;
    }

    public boolean temporaria() {
        return temporaria;
    }

    public String codigoExterno() {
        return codigoExterno;
    }

    public String requisicaoExternaId() {
        return requisicaoExternaId;
    }

    private static String mensagemSegura(Tipo tipo) {
        return MENSAGENS.get(Objects.requireNonNull(tipo, "O tipo da falha é obrigatório"));
    }

    public enum Tipo {
        CONFIGURACAO,
        AUTENTICACAO,
        ACESSO_NEGADO,
        REQUISICAO_INVALIDA,
        LIMITE,
        INDISPONIVEL,
        TEMPO_ESGOTADO,
        CIRCUITO_ABERTO,
        PROCESSAMENTO_FALHOU,
        PROCESSAMENTO_CANCELADO,
        RESPOSTA_INVALIDA
    }
}
