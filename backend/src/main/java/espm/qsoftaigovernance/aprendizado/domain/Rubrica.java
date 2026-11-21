package espm.qsoftaigovernance.aprendizado.domain;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public record Rubrica(List<String> marcadoresObrigatorios, List<String> termosChave, List<Criterio> criterios) {
    private static final Pattern ACENTOS = Pattern.compile("\\p{M}+");

    public record Criterio(String codigo, String descricao, boolean obrigatorio, Verificacao verificacao,
                           String feedback) { }

    public record Verificacao(
            Tipo tipo, List<Padrao> padroes, List<String> marcadores, List<String> termos, Integer minimo,
            List<String> expressoes, String expressao, Integer minimoCaracteres, Integer maximoCaracteres
    ) { }

    public enum Tipo {
        AUSENCIA_DE_PADRAO, PRESENCA_DE_MARCADOR, PRESENCA_DE_TERMOS, PRESENCA_DE_EXPRESSAO, CONTAGEM_MINIMA, EXTENSAO
    }

    public enum Padrao {
        CPF("(?<!\\d)(?:\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2}|\\d{11})(?!\\d)"),
        CNPJ("(?<!\\d)(?:\\d{2}\\.\\d{3}\\.\\d{3}/\\d{4}-\\d{2}|\\d{14})(?!\\d)"),
        EMAIL("[a-z0-9.!#$%&'*+/=?^_\\x60{|}~-]+@[a-z0-9-]+(?:\\.[a-z0-9-]+)+"),
        TELEFONE("(?<!\\d)(?:(?:\\+55[ -]?)?(?:\\(\\d{2}\\)|\\d{2})[ -]?)?\\d{4,5}[- ]\\d{4}(?!\\d)"),
        CARTAO("(?<!\\d)\\d{4}(?:[ -]?\\d{4}){3}(?!\\d)");

        private final Pattern expressao;

        Padrao(String expressao) {
            this.expressao = Pattern.compile(expressao);
        }
    }

    public record Resultado(boolean aprovado, List<String> atendidos, List<String> naoAtendidos, List<String> feedback) { }

    public Resultado avaliar(String texto) {
        String normalizado = normalizar(texto);
        var atendidos = new ArrayList<String>();
        var naoAtendidos = new ArrayList<String>();
        var feedback = new ArrayList<String>();
        boolean aprovado = true;
        for (var criterio : criterios) {
            if (atende(criterio.verificacao(), normalizado)) {
                atendidos.add(criterio.codigo());
            } else {
                naoAtendidos.add(criterio.codigo());
                feedback.add(criterio.feedback());
                aprovado &= !criterio.obrigatorio();
            }
        }
        return new Resultado(aprovado, List.copyOf(atendidos), List.copyOf(naoAtendidos), List.copyOf(feedback));
    }

    public List<String> feedbackPara(List<String> naoAtendidos) {
        return criterios.stream().filter(criterio -> naoAtendidos.contains(criterio.codigo()))
                .map(Criterio::feedback).toList();
    }

    public boolean compativelCom(String enunciado) {
        String normalizado = normalizar(enunciado);
        return declaradosNoEnunciado(marcadoresObrigatorios, normalizado)
                && declaradosNoEnunciado(termosChave, normalizado)
                && criterios != null && criterios.stream().anyMatch(Criterio::obrigatorio);
    }

    private static boolean declaradosNoEnunciado(List<String> valores, String enunciado) {
        return valores != null && !valores.isEmpty()
                && valores.stream().allMatch(valor -> valor != null && !valor.isBlank()
                        && enunciado.contains(normalizar(valor)));
    }

    private static boolean atende(Verificacao verificacao, String texto) {
        return switch (verificacao.tipo()) {
            case AUSENCIA_DE_PADRAO -> verificacao.padroes().stream()
                    .noneMatch(padrao -> padrao.expressao.matcher(texto).find());
            case PRESENCA_DE_MARCADOR -> presentes(verificacao.marcadores(), texto) > 0;
            case PRESENCA_DE_TERMOS -> presentes(verificacao.termos(), texto) >= verificacao.minimo();
            case PRESENCA_DE_EXPRESSAO -> presentes(verificacao.expressoes(), texto) > 0;
            case CONTAGEM_MINIMA -> atingeContagem(verificacao, texto);
            case EXTENSAO -> atendeExtensao(verificacao, texto.length());
        };
    }

    private static boolean atingeContagem(Verificacao verificacao, String texto) {
        return Pattern.compile(Pattern.quote(normalizar(verificacao.expressao())))
                .matcher(texto).results().limit(verificacao.minimo()).count() == verificacao.minimo();
    }

    private static boolean atendeExtensao(Verificacao verificacao, int quantidade) {
        return quantidade >= verificacao.minimoCaracteres() && quantidade <= verificacao.maximoCaracteres();
    }

    private static long presentes(List<String> termos, String texto) {
        return termos.stream().map(Rubrica::normalizar).distinct().filter(texto::contains).count();
    }

    private static String normalizar(String texto) {
        return ACENTOS.matcher(Normalizer.normalize(texto.toLowerCase(Locale.ROOT), Normalizer.Form.NFD))
                .replaceAll("");
    }
}
