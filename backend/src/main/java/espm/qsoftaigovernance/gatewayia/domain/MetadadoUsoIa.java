package espm.qsoftaigovernance.gatewayia.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Metadados permitidos de uma chamada, sem prompt ou resposta. */
public record MetadadoUsoIa(
        UUID id,
        Instant ocorridoEm,
        String tenantId,
        String usuarioId,
        String provedor,
        String modelo,
        Long tokensEntrada,
        Long tokensSaida,
        BigDecimal custoUsd,
        BigDecimal latenciaMs,
        Status status,
        String tipoErro,
        String codigoErro,
        CategoriaRisco categoriaRisco,
        String requisicaoExternaId
) {

    public MetadadoUsoIa {
        validarIdentificacao(id, ocorridoEm);
        tenantId = textoObrigatorio(tenantId, "tenant", 64);
        usuarioId = textoObrigatorio(usuarioId, "usuário", 64);
        provedor = textoObrigatorio(provedor, "provedor", 100);
        modelo = textoObrigatorio(modelo, "modelo", 150);
        validarNaoNegativo(tokensEntrada, "tokens de entrada");
        validarNaoNegativo(tokensSaida, "tokens de saída");
        validarDecimalNaoNegativo(custoUsd, "custo", 8);
        validarDecimalNaoNegativo(latenciaMs, "latência", 3);
        validarStatusObrigatorio(status);
        tipoErro = textoOpcional(tipoErro, "tipo de erro", 64);
        codigoErro = identificadorTecnicoOpcional(codigoErro, 100);
        requisicaoExternaId = identificadorTecnicoOpcional(requisicaoExternaId, 512);
        validarCoerencia(status, latenciaMs, categoriaRisco, tipoErro, codigoErro);
    }

    private static void validarIdentificacao(UUID id, Instant ocorridoEm) {
        if (id == null || ocorridoEm == null) {
            throw new IllegalArgumentException("Identificador e timestamp do metadado são obrigatórios");
        }
    }

    private static void validarStatusObrigatorio(Status status) {
        if (status == null) {
            throw new IllegalArgumentException("O status do metadado é obrigatório");
        }
    }

    private static void validarCoerencia(
            Status status, BigDecimal latenciaMs, CategoriaRisco categoriaRisco,
            String tipoErro, String codigoErro
    ) {
        if (status == Status.CONCLUIDA && latenciaMs == null) {
            throw new IllegalArgumentException("Uma chamada concluída deve possuir latência");
        }
        if (status == Status.BLOQUEADA && categoriaRisco == null) {
            throw new IllegalArgumentException("Uma chamada bloqueada deve possuir categoria de risco");
        }
        if (status == Status.ERRO && tipoErro == null) {
            throw new IllegalArgumentException("Uma chamada com erro deve possuir tipo de erro");
        }
        if (status != Status.ERRO && (tipoErro != null || codigoErro != null)) {
            throw new IllegalArgumentException("Somente chamadas com erro podem possuir metadados de erro");
        }
    }

    private static String textoObrigatorio(String valor, String nome, int maximo) {
        var normalizado = textoOpcional(valor, nome, maximo);
        if (normalizado == null) {
            throw new IllegalArgumentException("O " + nome + " é obrigatório");
        }
        return normalizado;
    }

    private static String textoOpcional(String valor, String nome, int maximo) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        var normalizado = valor.strip();
        if (normalizado.length() > maximo || normalizado.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("O " + nome + " é inválido");
        }
        return normalizado;
    }

    private static String identificadorTecnicoOpcional(String valor, int maximo) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        var normalizado = valor.strip();
        return normalizado.length() <= maximo && normalizado.matches("[A-Za-z0-9._:-]+")
                ? normalizado
                : null;
    }

    private static void validarNaoNegativo(Long valor, String nome) {
        if (valor != null && valor < 0) {
            throw new IllegalArgumentException("A quantidade de " + nome + " não pode ser negativa");
        }
    }

    private static void validarDecimalNaoNegativo(BigDecimal valor, String nome, int escalaMaxima) {
        if (valor != null && (valor.signum() < 0 || valor.stripTrailingZeros().scale() > escalaMaxima)) {
            throw new IllegalArgumentException("O " + nome + " é inválido");
        }
    }

    public enum Status {
        CONCLUIDA,
        RECUSADA,
        INCOMPLETA,
        BLOQUEADA,
        ERRO
    }

    public enum CategoriaRisco {
        BAIXO,
        MEDIO,
        ALTO,
        CRITICO
    }
}
