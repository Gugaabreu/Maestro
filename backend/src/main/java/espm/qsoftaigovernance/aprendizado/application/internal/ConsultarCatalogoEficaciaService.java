package espm.qsoftaigovernance.aprendizado.application.internal;

import espm.qsoftaigovernance.aprendizado.application.AprendizadoException;
import espm.qsoftaigovernance.aprendizado.application.ConsultarCatalogoEficaciaUseCase;
import espm.qsoftaigovernance.aprendizado.application.spi.CatalogoEficaciaRepository;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import static espm.qsoftaigovernance.aprendizado.application.AprendizadoException.Tipo.INVALIDO;

@Service
public class ConsultarCatalogoEficaciaService implements ConsultarCatalogoEficaciaUseCase {
    static final int AMOSTRA_MINIMA = 5;
    private final CatalogoEficaciaRepository repositorio;
    private final EscopoEmpresaUseCase escopo;

    public ConsultarCatalogoEficaciaService(CatalogoEficaciaRepository repositorio, EscopoEmpresaUseCase escopo) {
        this.repositorio = repositorio;
        this.escopo = escopo;
    }

    @Override
    public Catalogo consultar(String empresaId, LocalDate inicio, LocalDate fim) {
        if (inicio == null || fim == null || !inicio.isBefore(fim) || ChronoUnit.DAYS.between(inicio, fim) > 366) {
            throw new AprendizadoException(INVALIDO);
        }
        var contexto = escopo.exigirConsultaMetricas(empresaId);
        if (contexto.funcionarioId() != null || contexto.usuarioIdAuditoria() != null) {
            throw new espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException();
        }
        var departamento = contexto.departamentoPermitidoId();
        var grupos = new LinkedHashMap<String, List<CatalogoEficaciaRepository.Observacao>>();
        for (var item : repositorio.consultar(empresaId, departamento, inicio, fim)) {
            grupos.computeIfAbsent(item.licaoId() + ":" + item.demonstracao(), chave -> new ArrayList<>()).add(item);
        }
        var itens = grupos.values().stream().map(this::agregar).toList();
        return new Catalogo(inicio, fim, departamento == null ? "EMPRESA" : "DEPARTAMENTO", departamento,
                AMOSTRA_MINIMA,
                "Comparação descritiva em janelas de mesma duração; correlação não prova que a lição causou a variação.", itens);
    }

    private Item agregar(List<CatalogoEficaciaRepository.Observacao> linhas) {
        var primeira = linhas.getFirst();
        int oferecidas = (int) linhas.stream().filter(CatalogoEficaciaRepository.Observacao::oferecida).count();
        int iniciadas = (int) linhas.stream().filter(CatalogoEficaciaRepository.Observacao::iniciada).count();
        var concluidas = linhas.stream().filter(CatalogoEficaciaRepository.Observacao::concluida).toList();
        var utilidades = concluidas.stream().filter(item -> item.utilidade() != null).toList();
        int tentativas = concluidas.stream().mapToInt(CatalogoEficaciaRepository.Observacao::tentativas).sum();
        int aprovadas = concluidas.stream().mapToInt(CatalogoEficaciaRepository.Observacao::aprovadas).sum();
        var utilidade = medida(mediaUtilidade(utilidades), utilidades.size(), "Nota média de utilidade percebida (1 a 5).");
        var desafio = medida(tentativas == 0 ? null : percentual(aprovadas, tentativas), tentativas,
                "Percentual de tentativas de desafio aprovadas.");
        var sucesso = variacao(concluidas, true);
        var tokens = variacao(concluidas, false);
        var classificacao = classificar(concluidas.size(), utilidade, desafio, sucesso, tokens);
        var evidencia = evidencia(concluidas.size());
        var recomendacao = recomendacao(classificacao);
        boolean alcanceSuprimido = suprimirAlcance(oferecidas, iniciadas, concluidas.size());
        return new Item(primeira.licaoId().toString(), primeira.codigo(), primeira.titulo(), primeira.versao(),
                primeira.papel(), primeira.origem(), primeira.demonstracao(), classificacao,
                new Alcance(alcanceSuprimido ? null : oferecidas, alcanceSuprimido ? null : iniciadas,
                        alcanceSuprimido ? null : concluidas.size(), alcanceSuprimido ? null : linhas.size(),
                        alcanceSuprimido), utilidade, desafio,
                sucesso, tokens, evidencia, recomendacao);
    }

    private static String evidencia(int conclusoes) {
        if (conclusoes < AMOSTRA_MINIMA) {
            return "A amostra de conclusões está abaixo do mínimo; medidas e contagens de grupos pequenos permanecem protegidas.";
        }
        return "Foram observadas " + conclusoes + " conclusões nesta versão e período.";
    }

    private static String recomendacao(String classificacao) {
        return switch (classificacao) {
            case "AJUDOU" -> "Manter a lição e acompanhar novas janelas.";
            case "NAO_AJUDOU" -> "Revisar conteúdo, desafio e gatilho antes de ampliar a oferta.";
            default -> "Coletar mais observações antes de manter, ajustar ou retirar.";
        };
    }

    private static boolean suprimirAlcance(int oferecidas, int iniciadas, int concluidas) {
        return grupoPequeno(oferecidas) || grupoPequeno(iniciadas) || grupoPequeno(concluidas);
    }

    private static boolean grupoPequeno(int quantidade) {
        return quantidade > 0 && quantidade < AMOSTRA_MINIMA;
    }

    private static Medida medida(BigDecimal valor, int denominador, String significado) {
        boolean suprimida = denominador < AMOSTRA_MINIMA;
        return new Medida(suprimida ? null : valor, suprimida ? null : denominador, suprimida, significado);
    }

    private static BigDecimal mediaUtilidade(List<CatalogoEficaciaRepository.Observacao> linhas) {
        if (linhas.isEmpty()) return null;
        return BigDecimal.valueOf(linhas.stream().mapToInt(CatalogoEficaciaRepository.Observacao::utilidade).sum())
                .divide(BigDecimal.valueOf(linhas.size()), 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal percentual(int parte, int total) {
        return BigDecimal.valueOf(parte).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
    }

    private static Variacao variacao(List<CatalogoEficaciaRepository.Observacao> linhas, boolean sucesso) {
        var comparaveis = linhas.stream().filter(item -> sucesso
                ? item.sucessoAntes() != null && item.sucessoDepois() != null
                : item.tokensAntes() != null && item.tokensDepois() != null).toList();
        boolean suprimida = comparaveis.size() < AMOSTRA_MINIMA;
        if (suprimida) return new Variacao(null, null, null, null, true,
                sucesso ? "Variação observada da taxa de sucesso." : "Variação observada de tokens por chamada.");
        var antes = media(comparaveis, sucesso, false);
        var depois = media(comparaveis, sucesso, true);
        var delta = antes.signum() == 0 ? null : depois.subtract(antes).multiply(BigDecimal.valueOf(100))
                .divide(antes, 2, RoundingMode.HALF_UP);
        return new Variacao(antes, depois, delta, comparaveis.size(), false,
                sucesso ? "Variação observada da taxa de sucesso; maior não implica causalidade."
                        : "Variação observada de tokens por chamada; menor não implica causalidade.");
    }

    private static BigDecimal media(List<CatalogoEficaciaRepository.Observacao> itens, boolean sucesso, boolean depois) {
        var soma = itens.stream().map(item -> sucesso
                ? (depois ? item.sucessoDepois() : item.sucessoAntes())
                : (depois ? item.tokensDepois() : item.tokensAntes())).reduce(BigDecimal.ZERO, BigDecimal::add);
        return soma.divide(BigDecimal.valueOf(itens.size()), 2, RoundingMode.HALF_UP);
    }

    static String classificar(int concluintes, Medida utilidade, Medida desafio, Variacao sucesso, Variacao tokens) {
        if (semCobertura(concluintes, utilidade, desafio, sucesso, tokens)) return "SEM_EVIDENCIA";
        boolean variacaoFavoravel = variacaoFavoravel(sucesso, tokens);
        if (utilidade.valor().compareTo(BigDecimal.valueOf(4)) >= 0
                && desafio.valor().compareTo(BigDecimal.valueOf(70)) >= 0 && variacaoFavoravel) return "AJUDOU";
        return evidenciaNegativa(utilidade, desafio) ? "NAO_AJUDOU" : "SEM_EVIDENCIA";
    }

    private static boolean semCobertura(int concluintes, Medida utilidade, Medida desafio,
                                        Variacao sucesso, Variacao tokens) {
        if (concluintes < AMOSTRA_MINIMA) return true;
        return utilidade.suprimida() || desafio.suprimida() || sucesso.suprimida() || tokens.suprimida();
    }

    private static boolean variacaoFavoravel(Variacao sucesso, Variacao tokens) {
        return atingiuLimite(sucesso.variacaoPercentual(), BigDecimal.valueOf(5), true)
                || atingiuLimite(tokens.variacaoPercentual(), BigDecimal.valueOf(-5), false);
    }

    private static boolean atingiuLimite(BigDecimal valor, BigDecimal limite, boolean crescente) {
        if (valor == null) return false;
        int comparacao = valor.compareTo(limite);
        return crescente ? comparacao >= 0 : comparacao <= 0;
    }

    private static boolean evidenciaNegativa(Medida utilidade, Medida desafio) {
        return utilidade.valor().compareTo(BigDecimal.valueOf(3)) < 0
                || desafio.valor().compareTo(BigDecimal.valueOf(50)) < 0;
    }
}
