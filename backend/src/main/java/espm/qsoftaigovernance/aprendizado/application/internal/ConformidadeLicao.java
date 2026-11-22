package espm.qsoftaigovernance.aprendizado.application.internal;

import espm.qsoftaigovernance.aprendizado.application.spi.GeradorLicao.LicaoMestra;
import espm.qsoftaigovernance.aprendizado.application.spi.GeradorLicao.Resultado;
import espm.qsoftaigovernance.aprendizado.domain.Rubrica;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public final class ConformidadeLicao {
    private static final Pattern NUMERO = Pattern.compile("[+−-]?\\p{Nd}+(?:[.,]\\p{Nd}+)*(?:\\h*[%‰])?");
    private static final Pattern ESPACO_HORIZONTAL = Pattern.compile("\\h+");
    private static final Pattern MARCADOR = Pattern.compile("\\[[A-Z][A-Z0-9_]+\\]");
    private static final Pattern LINK = Pattern.compile("(?i)(?:https?://|www\\.)\\S+");

    private ConformidadeLicao() { }

    public enum Motivo {
        ESTRUTURA_INVALIDA,
        PROCEDENCIA_INVALIDA,
        ALTERACAO_DE_CONTEUDO_CURADO,
        RUBRICA_INCOMPATIVEL,
        NUMERO_NOVO,
        MARCADOR_OU_LINK_NOVO,
        DADO_PESSOAL
    }

    /** Confere apenas condições observáveis. A equivalência semântica da prática e do desafio não é aferida. */
    public static Optional<Motivo> validar(LicaoMestra mestra, Resultado variante, Rubrica rubrica) {
        if (!possuiQuatroBlocos(variante)) {
            return Optional.of(Motivo.ESTRUTURA_INVALIDA);
        }
        if (!possuiProcedencia(variante)) {
            return Optional.of(Motivo.PROCEDENCIA_INVALIDA);
        }
        if (!preservaTeoriaEConceito(mestra, variante)) {
            return Optional.of(Motivo.ALTERACAO_DE_CONTEUDO_CURADO);
        }
        if (!rubrica.compativelCom(variante.desafio())) {
            return Optional.of(Motivo.RUBRICA_INCOMPATIVEL);
        }
        if (introduz(NUMERO, mestra, variante)) {
            return Optional.of(Motivo.NUMERO_NOVO);
        }
        if (introduz(MARCADOR, mestra, variante) || introduz(LINK, mestra, variante)) {
            return Optional.of(Motivo.MARCADOR_OU_LINK_NOVO);
        }
        if (contemPadraoPessoal(rubrica, variante)) {
            return Optional.of(Motivo.DADO_PESSOAL);
        }
        return Optional.empty();
    }

    private static boolean possuiQuatroBlocos(Resultado variante) {
        return variante != null && blocoValido(variante.teoria()) && blocoValido(variante.conceito())
                && blocoValido(variante.pratica()) && blocoValido(variante.desafio());
    }

    private static boolean blocoValido(String texto) {
        return preenchido(texto) && texto.indexOf('\0') < 0;
    }

    private static boolean possuiProcedencia(Resultado variante) {
        return blocoValido(variante.modelo()) && variante.modelo().length() <= 200
                && blocoValido(variante.traceId()) && variante.traceId().length() <= 128;
    }

    private static boolean preenchido(String texto) {
        return texto != null && !texto.isBlank();
    }

    private static boolean preservaTeoriaEConceito(LicaoMestra mestra, Resultado variante) {
        return mestra.teoria().strip().equals(variante.teoria().strip())
                && mestra.conceito().strip().equals(variante.conceito().strip());
    }

    private static boolean introduz(Pattern padrao, LicaoMestra mestra, Resultado variante) {
        return !ocorrencias(padrao, mestra.pratica()).containsAll(ocorrencias(padrao, variante.pratica()))
                || !ocorrencias(padrao, mestra.desafio()).containsAll(ocorrencias(padrao, variante.desafio()));
    }

    private static Set<String> ocorrencias(Pattern padrao, String texto) {
        return padrao.matcher(texto.toUpperCase(Locale.ROOT)).results()
                .map(MatchResult::group)
                .map(ocorrencia -> ESPACO_HORIZONTAL.matcher(ocorrencia).replaceAll(""))
                .collect(Collectors.toSet());
    }

    private static boolean contemPadraoPessoal(Rubrica rubrica, Resultado variante) {
        var criteriosPrivacidade = rubrica.criterios().stream()
                .filter(criterio -> criterio.verificacao().tipo() == Rubrica.Tipo.AUSENCIA_DE_PADRAO)
                .toList();
        var filtro = new Rubrica(List.of(), List.of(), criteriosPrivacidade);
        String conteudo = String.join("\n", variante.teoria(), variante.conceito(), variante.pratica(), variante.desafio());
        return !filtro.avaliar(conteudo).naoAtendidos().isEmpty();
    }
}
