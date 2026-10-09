package espm.qsoftaigovernance.ingestao.infrastructure;

import espm.qsoftaigovernance.governanca.application.RegistrarConsumoIaCommand;
import espm.qsoftaigovernance.governanca.application.ValidarConsumoIaUseCase;
import espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.Linha;
import espm.qsoftaigovernance.ingestao.application.ImportacaoException;
import espm.qsoftaigovernance.ingestao.application.NormalizadorBaseTratada;
import espm.qsoftaigovernance.ingestao.application.TipoArquivoCsv;
import espm.qsoftaigovernance.ingestao.application.TipoArquivoCsv.Campo;
import espm.qsoftaigovernance.ingestao.application.spi.ArquivoCsvParser;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static espm.qsoftaigovernance.ingestao.application.ImportacaoException.Tipo.ARQUIVO_MUITO_GRANDE;
import static espm.qsoftaigovernance.ingestao.application.ImportacaoException.Tipo.ESQUEMA_INVALIDO;
import static espm.qsoftaigovernance.ingestao.application.ImportacaoException.Tipo.REQUISICAO_INVALIDA;
import static espm.qsoftaigovernance.ingestao.application.ImportacaoException.Tipo.TIPO_ARQUIVO_DESCONHECIDO;

/** Identifica e valida estruturalmente os 17 contratos CSV v1 do MVP. */
@Component
public class CsvMvpParser implements ArquivoCsvParser {

    private static final int MAXIMO_REGISTROS_CSV = 10_001;
    private static final DateTimeFormatter DATA_HORA = new DateTimeFormatterBuilder()
            .appendValue(ChronoField.YEAR, 4).appendPattern("-MM-dd['T'][ ]HH:mm:ss")
            .toFormatter().withResolverStyle(ResolverStyle.STRICT);

    private final ValidarConsumoIaUseCase validarConsumo;

    public CsvMvpParser(ValidarConsumoIaUseCase validarConsumo) {
        this.validarConsumo = validarConsumo;
    }

    @Override
    public Resultado analisar(String nomeArquivo, byte[] conteudo, String empresaId) {
        var tipo = TipoArquivoCsv.identificar(nomeArquivo).orElseThrow(() -> new ImportacaoException(
                TIPO_ARQUIVO_DESCONHECIDO,
                "O tipo do arquivo não é reconhecido. Use um dos 17 nomes CSV documentados para o MVP."
        ));
        var registros = lerCsv(decodificar(conteudo));
        if (registros.isEmpty()) {
            throw new ImportacaoException(ESQUEMA_INVALIDO, "O arquivo CSV deve conter um cabeçalho.");
        }
        var cabecalho = mapearCabecalho(registros.getFirst(), tipo);
        var linhas = new ArrayList<Linha>();
        var chavesNoArquivo = new HashSet<String>();

        for (var indice = 1; indice < registros.size(); indice++) {
            var numeroLinha = indice + 1;
            var valores = registros.get(indice);
            if (valores.stream().allMatch(String::isBlank)) {
                continue;
            }
            if (valores.size() != cabecalho.size()) {
                linhas.add(invalida(numeroLinha, "Quantidade de colunas diferente do cabeçalho."));
                continue;
            }
            try {
                var registro = registro(valores, cabecalho, tipo);
                validarTenant(registro, tipo, empresaId);
                validarTipos(registro, tipo);
                var chave = chave(registro, tipo);
                if (!chavesNoArquivo.add(chave)) {
                    linhas.add(invalida(numeroLinha,
                            "Identificador duplicado dentro do arquivo para " + tipo.nomeArquivo() + "."));
                    continue;
                }
                var consumo = tipo == TipoArquivoCsv.AI_USAGE_LOGS
                        ? converterConsumo(registro, empresaId)
                        : null;
                if (consumo != null) {
                    validarConsumo.validar(consumo);
                }
                linhas.add(new Linha(numeroLinha, true, null, registro, consumo, chave));
            } catch (CampoInvalidoException exception) {
                linhas.add(invalida(numeroLinha, exception.getMessage(), chavePossivel(valores, cabecalho, tipo)));
            } catch (IllegalArgumentException exception) {
                linhas.add(invalida(numeroLinha,
                        "Campos fora do contrato permitido para " + tipo.nomeArquivo() + ".",
                        chavePossivel(valores, cabecalho, tipo)));
            }
        }

        if (linhas.isEmpty()) {
            throw new ImportacaoException(REQUISICAO_INVALIDA, "O arquivo CSV não contém linhas de dados.");
        }
        return new Resultado(tipo, TipoArquivoCsv.VERSAO_ATUAL, List.copyOf(linhas));
    }

    private static Linha invalida(int numero, String erro) {
        return invalida(numero, erro, null);
    }

    private static Linha invalida(int numero, String erro, String chave) {
        return new Linha(numero, false, erro, null, null, chave);
    }

    private static String chavePossivel(List<String> valores, Map<String, Integer> cabecalho, TipoArquivoCsv tipo) {
        var registro = registro(valores, cabecalho, tipo);
        return tipo.chaves().stream().allMatch(campo -> !registro.get(campo).isBlank())
                ? chave(registro, tipo) : null;
    }

    private static Map<String, Integer> mapearCabecalho(List<String> valores, TipoArquivoCsv tipo) {
        var mapa = new LinkedHashMap<String, Integer>();
        for (var indice = 0; indice < valores.size(); indice++) {
            var coluna = valores.get(indice).trim();
            if (coluna.isEmpty()) {
                throw new ImportacaoException(ESQUEMA_INVALIDO, "O cabeçalho contém uma coluna sem nome.");
            }
            if (mapa.put(coluna, indice) != null) {
                throw new ImportacaoException(ESQUEMA_INVALIDO, "O cabeçalho possui colunas duplicadas.");
            }
        }
        if (!mapa.keySet().equals(tipo.colunas())) {
            throw new ImportacaoException(ESQUEMA_INVALIDO,
                    "O cabeçalho deve conter exatamente as colunas da versão v1 de " + tipo.nomeArquivo() + ".");
        }
        return mapa;
    }

    private static Map<String, String> registro(
            List<String> valores,
            Map<String, Integer> cabecalho,
            TipoArquivoCsv tipo
    ) {
        var registro = new LinkedHashMap<String, String>();
        for (var coluna : tipo.campos().keySet()) {
            registro.put(coluna, valores.get(cabecalho.get(coluna)).trim());
        }
        return java.util.Collections.unmodifiableMap(registro);
    }

    private static void validarTenant(Map<String, String> registro, TipoArquivoCsv tipo, String empresaEsperada) {
        if (tipo.possuiEmpresaNoArquivo() && !empresaEsperada.equals(registro.get("company_id"))) {
            throw new CampoInvalidoException("company_id não corresponde ao tenant autenticado.");
        }
    }

    private static void validarTipos(Map<String, String> registro, TipoArquivoCsv tipo) {
        for (Campo campo : tipo.campos().values()) {
            var valor = registro.get(campo.nome());
            if (valor == null || valor.isBlank()) {
                if (campo.obrigatorio()) {
                    throw new CampoInvalidoException(campo.nome() + " é obrigatório.");
                }
                continue;
            }
            try {
                switch (campo.tipo()) {
                    case TEXTO -> {
                        // Presença já validada; limites específicos pertencem à etapa de persistência.
                    }
                    case INTEIRO -> new BigInteger(valor);
                    case DECIMAL -> new BigDecimal(valor);
                    case DATA -> LocalDate.parse(valor, DateTimeFormatter.ISO_LOCAL_DATE);
                    case DATA_HORA -> LocalDateTime.parse(valor, DATA_HORA);
                    case ANO_MES -> YearMonth.parse(valor);
                    case BOOLEANO -> validarBooleano(valor);
                }
            } catch (NumberFormatException | DateTimeParseException exception) {
                throw new CampoInvalidoException(campo.nome() + " possui formato inválido.");
            }
        }
    }

    private static void validarBooleano(String valor) {
        if (!"true".equalsIgnoreCase(valor) && !"false".equalsIgnoreCase(valor)) {
            throw new CampoInvalidoException("O valor booleano é inválido.");
        }
    }

    private static String chave(Map<String, String> registro, TipoArquivoCsv tipo) {
        return tipo.chaves().stream().map(registro::get).map(valor -> valor == null ? "" : valor)
                .reduce((esquerda, direita) -> esquerda + '\u001f' + direita).orElseThrow();
    }

    private static RegistrarConsumoIaCommand converterConsumo(
            Map<String, String> registro,
            String empresaEsperada
    ) {
        var empresaArquivo = obrigatorio(registro, "company_id");
        if (!empresaEsperada.equals(empresaArquivo)) {
            throw new CampoInvalidoException("company_id não corresponde ao tenant autenticado.");
        }
        return new RegistrarConsumoIaCommand(
                obrigatorio(registro, "usage_id"),
                dataHora(registro.get("timestamp")),
                obrigatorio(registro, "employee_id"),
                empresaArquivo,
                obrigatorio(registro, "department_id"),
                obrigatorio(registro, "ai_tool_id"),
                obrigatorio(registro, "model_id"),
                obrigatorio(registro, "application"),
                inteiro(registro, "request_count"),
                longo(registro, "input_tokens"),
                longo(registro, "output_tokens"),
                latencia(registro.get("latency_ms")),
                obrigatorio(registro, "request_status"),
                opcional(registro.get("project_id")),
                opcional(registro.get("cost_center"))
        );
    }

    private static String obrigatorio(Map<String, String> registro, String campo) {
        var normalizado = opcional(registro.get(campo));
        if (normalizado == null) {
            throw new CampoInvalidoException(campo + " é obrigatório.");
        }
        return normalizado;
    }

    private static String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    private static LocalDateTime dataHora(String valor) {
        try {
            return LocalDateTime.parse(valor, DATA_HORA);
        } catch (DateTimeParseException exception) {
            throw new CampoInvalidoException("timestamp deve seguir uuuu-MM-dd HH:mm:ss.");
        }
    }

    private static Integer inteiro(Map<String, String> registro, String campo) {
        try {
            return Integer.valueOf(obrigatorio(registro, campo));
        } catch (NumberFormatException exception) {
            throw new CampoInvalidoException(campo + " deve ser um inteiro válido.");
        }
    }

    private static Long longo(Map<String, String> registro, String campo) {
        try {
            return Long.valueOf(obrigatorio(registro, campo));
        } catch (NumberFormatException exception) {
            throw new CampoInvalidoException(campo + " deve ser um inteiro válido.");
        }
    }

    private static BigDecimal latencia(String valor) {
        try {
            return NormalizadorBaseTratada.normalizarLatenciaMs(valor);
        } catch (IllegalArgumentException exception) {
            throw new CampoInvalidoException("latency_ms deve ser um decimal não negativo ou vazio.");
        }
    }

    private static String decodificar(byte[] conteudo) {
        try {
            var decoder = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            var texto = decoder.decode(ByteBuffer.wrap(conteudo)).toString();
            return texto.startsWith("\uFEFF") ? texto.substring(1) : texto;
        } catch (CharacterCodingException exception) {
            throw new ImportacaoException(REQUISICAO_INVALIDA, "O arquivo deve utilizar codificação UTF-8.");
        }
    }

    private static List<List<String>> lerCsv(String texto) {
        var estado = new EstadoCsv();
        for (var indice = 0; indice < texto.length(); indice++) {
            var atual = texto.charAt(indice);
            var possuiProximo = indice + 1 < texto.length();
            var proximo = possuiProximo ? texto.charAt(indice + 1) : '\0';
            if (estado.processar(atual, proximo, possuiProximo)) {
                indice++;
            }
        }
        return estado.finalizar();
    }

    private static final class EstadoCsv {
        private final List<List<String>> linhas = new ArrayList<>();
        private final List<String> linha = new ArrayList<>();
        private final StringBuilder campo = new StringBuilder();
        private boolean entreAspas;
        private boolean aspasFechadas;

        private boolean processar(char atual, char proximo, boolean possuiProximo) {
            return entreAspas
                    ? processarEntreAspas(atual, proximo, possuiProximo)
                    : processarForaDeAspas(atual, proximo, possuiProximo);
        }

        private boolean processarEntreAspas(char atual, char proximo, boolean possuiProximo) {
            if (atual == '"' && possuiProximo && proximo == '"') {
                campo.append('"');
                return true;
            }
            if (atual == '"') {
                entreAspas = false;
                aspasFechadas = true;
            } else {
                campo.append(atual);
            }
            return false;
        }

        private boolean processarForaDeAspas(char atual, char proximo, boolean possuiProximo) {
            validarCaractereAposAspas(atual);
            if (atual == '"') {
                iniciarCampoComAspas();
            } else if (atual == ',') {
                finalizarCampo();
            } else if (atual == '\n' || atual == '\r') {
                finalizarLinha();
                return atual == '\r' && possuiProximo && proximo == '\n';
            } else {
                campo.append(atual);
            }
            return false;
        }

        private void validarCaractereAposAspas(char atual) {
            if (aspasFechadas && atual != ',' && atual != '\n' && atual != '\r') {
                throw new ImportacaoException(REQUISICAO_INVALIDA,
                        "O arquivo CSV contém caracteres após o fechamento de aspas.");
            }
        }

        private void iniciarCampoComAspas() {
            if (!campo.isEmpty()) {
                throw new ImportacaoException(REQUISICAO_INVALIDA,
                        "O arquivo CSV contém aspas em posição inválida.");
            }
            entreAspas = true;
        }

        private void finalizarCampo() {
            linha.add(campo.toString());
            campo.setLength(0);
            aspasFechadas = false;
        }

        private void finalizarLinha() {
            finalizarCampo();
            linhas.add(List.copyOf(linha));
            validarQuantidadeRegistros(linhas.size());
            linha.clear();
        }

        private List<List<String>> finalizar() {
            if (entreAspas) {
                throw new ImportacaoException(REQUISICAO_INVALIDA, "O arquivo CSV contém aspas não finalizadas.");
            }
            if (!campo.isEmpty() || !linha.isEmpty()) {
                finalizarLinha();
            }
            return linhas;
        }
    }

    private static void validarQuantidadeRegistros(int quantidade) {
        if (quantidade > MAXIMO_REGISTROS_CSV) {
            throw new ImportacaoException(ARQUIVO_MUITO_GRANDE,
                    "O arquivo deve possuir no máximo 10000 linhas de dados.");
        }
    }

    private static final class CampoInvalidoException extends IllegalArgumentException {
        private CampoInvalidoException(String mensagem) {
            super(mensagem);
        }
    }
}
