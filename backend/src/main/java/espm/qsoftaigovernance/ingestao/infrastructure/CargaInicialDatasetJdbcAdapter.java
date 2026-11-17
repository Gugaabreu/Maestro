package espm.qsoftaigovernance.ingestao.infrastructure;

import espm.qsoftaigovernance.ingestao.application.CargaInicialDatasetUseCase.Arquivo;
import espm.qsoftaigovernance.ingestao.application.NormalizadorBaseTratada;
import espm.qsoftaigovernance.ingestao.application.spi.CargaInicialDatasetPort;
import espm.qsoftaigovernance.organizacao.application.NormalizarNomeOrganizacional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/** Persistência JDBC em lotes, com uma transação independente para cada CSV. */
@Repository
public class CargaInicialDatasetJdbcAdapter implements CargaInicialDatasetPort {

    private static final int TAMANHO_LOTE = 500;
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Map<String, Definicao> DEFINICOES = definicoes();
    private static final Map<String, Function<CsvStreamingReader.Registro, String>> CHAVES_NATURAIS = chavesNaturais();
    private static final Map<String, MapeadorRegistro> MAPEADORES = mapeadores();
    private static final Map<String, DecisorEscopo> DECISORES_ESCOPO = decisoresEscopo();
    private static final String SENHA_SINTETICA_BLOQUEADA =
            new BCryptPasswordEncoder().encode(UUID.randomUUID().toString());

    private final JdbcTemplate jdbc;
    private final CsvStreamingReader csv = new CsvStreamingReader();

    public CargaInicialDatasetJdbcAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void validarAtorGlobal(String atorId) {
        var quantidade = jdbc.queryForObject("""
                SELECT COUNT(*) FROM auth_users
                WHERE user_id = ? AND access_role = 'PLATFORM_ADMIN' AND active = TRUE
                """, Integer.class, atorId);
        if (quantidade == null || quantidade != 1) {
            throw new IllegalArgumentException("O ator da carga deve ser um PLATFORM_ADMIN ativo.");
        }
    }

    @Override
    public String localizarAtorGlobalPorEmail(String email) {
        var ids = jdbc.query("""
                SELECT user_id FROM auth_users
                WHERE email_normalized = LOWER(TRIM(?))
                  AND access_role = 'PLATFORM_ADMIN' AND active = TRUE
                """, (resultado, linha) -> resultado.getString("user_id"), email);
        if (ids.size() != 1) {
            throw new IllegalArgumentException("O ator da carga deve ser um PLATFORM_ADMIN ativo.");
        }
        return ids.getFirst();
    }

    @Override
    public void iniciar(UUID id, String empresa, String ator, Path diretorio, String manifesto, Instant inicio) {
        jdbc.update("""
                INSERT INTO initial_dataset_loads (
                    load_id, target_company_id, actor_user_id, source_directory,
                    manifest_sha256, status, started_at
                ) VALUES (?, ?, ?, ?, ?, 'RUNNING', ?)
                """, id, empresa, ator, diretorio.toAbsolutePath().normalize().toString(), manifesto,
                Timestamp.from(inicio));
    }

    @Override
    public void concluir(UUID id, Instant fim) {
        jdbc.update("""
                UPDATE initial_dataset_loads SET status = 'SUCCESS', finished_at = ?
                WHERE load_id = ? AND status = 'RUNNING'
                """, Timestamp.from(fim), id);
    }

    @Override
    public void falhar(UUID id, String arquivo, String mensagem, Instant fim) {
        jdbc.update("""
                UPDATE initial_dataset_loads
                SET status = 'FAILED', finished_at = ?, failure_file = ?, failure_message = ?
                WHERE load_id = ? AND status = 'RUNNING'
                """, Timestamp.from(fim), arquivo, limitar(mensagem, 500), id);
    }

    @Override
    public boolean arquivoJaCarregado(String empresa, String tipo, String sha256) {
        var quantidade = jdbc.queryForObject("""
                SELECT COUNT(*) FROM initial_dataset_file_idempotency
                WHERE target_company_id = ? AND file_type = ? AND source_sha256 = ?
                """, Integer.class, empresa, tipo, sha256);
        return quantidade != null && quantidade > 0;
    }

    @Override
    public Arquivo registrarDuplicado(UUID execucaoId, Path arquivo, String tipo, String sha256) {
        var resultado = new Arquivo(arquivo.getFileName().toString(), tipo, sha256, "DUPLICATE",
                0, 0, 0, 0, 0, 0, 0, null);
        registrarArquivo(execucaoId, resultado);
        return resultado;
    }

    @Override
    public void registrarFalha(UUID execucaoId, Arquivo resultado) {
        registrarArquivo(execucaoId, resultado);
    }

    @Override
    public CargaInicialEscopo prepararEscopo(Path diretorio, String empresa) {
        var projetos = proprietarios(diretorio.resolve("projects.csv"), "project_id");
        var colaboradores = proprietarios(diretorio.resolve("employees.csv"), "employee_id");
        var ferramentas = new HashSet<String>();
        var modelos = new HashSet<String>();
        coletarReferencias(diretorio, empresa, ferramentas, modelos);
        return new CargaInicialEscopo(Map.copyOf(projetos), Map.copyOf(colaboradores),
                Set.copyOf(ferramentas), Set.copyOf(modelos));
    }

    @Override
    @Transactional
    public Arquivo carregar(UUID execucaoId, Path arquivo, String tipo, String sha256,
                            String empresa, CargaInicialEscopo escopo) {
        var contagem = new Contagem();
        try {
            var definicao = definicao(tipo);
            var antes = contar(definicao, empresa);
            var lote = new ArrayList<List<Object>>(TAMANHO_LOTE);
            var cargos = new HashMap<String, String>();
            var chavesArquivo = new HashSet<String>();
            validarEmpresaDemoExistente(tipo, empresa);
            csv.ler(arquivo, definicao.cabecalho(), registro -> {
                contagem.lidas++;
                var decisao = decidirEscopo(tipo, registro, empresa, escopo);
                if (decisao == Decisao.OUTRO_TENANT) {
                    contagem.outrosTenants++;
                    return;
                }
                if (decisao == Decisao.REJEITAR) {
                    contagem.rejeitadas++;
                    throw new CargaInicialException("Referência cross-tenant ou inexistente em "
                            + arquivo.getFileName() + " na linha " + registro.linha());
                }
                if (!chavesArquivo.add(chaveNatural(tipo, registro))) {
                    throw new CargaInicialException("Chave natural duplicada em " + arquivo.getFileName()
                            + " na linha " + registro.linha());
                }
                var valores = new ArrayList<>(mapear(tipo, registro, empresa));
                if ("EMPLOYEES".equals(tipo)) {
                    var nome = RotulosSinteticos.corrigir(registro.texto("job_role"));
                    var normalizado = NormalizarNomeOrganizacional.normalizar(nome);
                    if (normalizado.isEmpty()) throw new CargaInicialException("Cargo vazio na linha " + registro.linha());
                    valores.add(cargos.computeIfAbsent(normalizado, chave -> obterOuCriarCargo(empresa, nome, chave)));
                }
                lote.add(valores);
                contagem.validas++;
                if (lote.size() == TAMANHO_LOTE) executarLote(definicao, lote, arquivo);
            });
            executarLote(definicao, lote, arquivo);
            if ("COMPANIES".equals(tipo)) {
                if (contagem.validas != 1) {
                    throw new CargaInicialException("companies.csv deve conter exatamente a empresa C01.");
                }
                jdbc.update("""
                        INSERT INTO demo_tenants (company_id, marked_at) VALUES (?, CURRENT_TIMESTAMP)
                        ON CONFLICT (company_id) DO NOTHING
                        """, empresa);
            }
            if ("APPROVED_AI_TOOLS".equals(tipo)) carregarDepartamentosAprovados(arquivo, empresa);
            var depois = contar(definicao, empresa);
            contagem.inseridas = depois - antes;
            contagem.existentes = contagem.validas - contagem.inseridas;
            var resultado = resultado(arquivo, tipo, sha256, "SUCCESS", contagem, null);
            registrarArquivo(execucaoId, resultado);
            jdbc.update("""
                    INSERT INTO initial_dataset_file_idempotency (
                        target_company_id, file_type, source_sha256, canonical_load_id, created_at
                    ) VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)
                    """, empresa, tipo, sha256, execucaoId);
            return resultado;
        } catch (RuntimeException exception) {
            contagem.rejeitadas = Math.max(contagem.rejeitadas,
                    contagem.lidas - contagem.validas - contagem.outrosTenants);
            var mensagem = exception instanceof CargaInicialException
                    ? exception.getMessage() : "Falha ao persistir " + arquivo.getFileName();
            var falha = resultado(arquivo, tipo, sha256, "FAILED", contagem, limitar(mensagem, 500));
            throw new CargaInicialException(mensagem, exception, falha);
        }
    }

    private String obterOuCriarCargo(String empresa, String nome, String normalizado) {
        jdbc.update("""
                INSERT INTO job_roles (job_role_id, company_id, job_role_name, job_role_name_normalized)
                VALUES (?, ?, ?, ?) ON CONFLICT (company_id, job_role_name_normalized) DO NOTHING
                """, UUID.randomUUID().toString(), empresa,
                NormalizarNomeOrganizacional.removerEspacosDeBorda(nome), normalizado);
        return jdbc.queryForObject("SELECT job_role_id FROM job_roles WHERE company_id = ? AND job_role_name_normalized = ?",
                String.class, empresa, normalizado);
    }

    @Override
    public void provisionarPessoasSinteticas(String empresa) {
        jdbc.update("""
                INSERT INTO auth_users (
                    user_id, company_id, email_normalized, password_hash, active,
                    access_role, failed_login_attempts, full_name
                )
                SELECT employee_id, company_id,
                       LOWER(employee_id) || '@dados-sinteticos.qsoft.local',
                       ?, active, 'COLLABORATOR', 0, 'Colaborador ' || employee_id
                FROM employees
                WHERE company_id = ?
                ON CONFLICT (user_id) DO NOTHING
                """, SENHA_SINTETICA_BLOQUEADA, empresa);
    }

    private void executarLote(Definicao definicao, List<List<Object>> lote, Path arquivo) {
        if (lote.isEmpty()) return;
        var resultados = jdbc.batchUpdate(definicao.sql(), lote, TAMANHO_LOTE,
                (statement, valores) -> preencher(statement, valores));
        if (Arrays.stream(resultados).flatMapToInt(Arrays::stream).anyMatch(resultado -> resultado == 0)) {
            throw new CargaInicialException("Conflito de chave natural com conteúdo diferente em "
                    + arquivo.getFileName());
        }
        lote.clear();
    }

    private static void preencher(PreparedStatement statement, List<Object> valores) throws java.sql.SQLException {
        for (var indice = 0; indice < valores.size(); indice++) statement.setObject(indice + 1, valores.get(indice));
    }

    private long contar(Definicao definicao, String empresa) {
        var total = jdbc.queryForObject(definicao.sqlContagem(), Long.class, empresa);
        return total == null ? 0 : total;
    }

    private void validarEmpresaDemoExistente(String tipo, String empresa) {
        if ("COMPANIES".equals(tipo)) return;
        var quantidade = jdbc.queryForObject("SELECT COUNT(*) FROM demo_tenants WHERE company_id = ?",
                Integer.class, empresa);
        if (quantidade == null || quantidade != 1) {
            throw new CargaInicialException("A empresa alvo não está marcada como tenant de demonstração.");
        }
    }

    private static String chaveNatural(String tipo, CsvStreamingReader.Registro r) {
        var extrator = CHAVES_NATURAIS.get(tipo);
        if (extrator == null) throw new CargaInicialException("Tipo sem chave natural: " + tipo);
        return extrator.apply(r);
    }

    private void registrarArquivo(UUID execucaoId, Arquivo arquivo) {
        jdbc.update("""
                INSERT INTO initial_dataset_load_files (
                    load_id, file_type, source_file_name, source_sha256, status,
                    rows_read, rows_valid, rows_inserted, rows_updated, rows_existing,
                    rows_rejected, rows_other_tenants, failure_message
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, execucaoId, arquivo.tipo(), arquivo.nome(), arquivo.sha256(), arquivo.status(),
                arquivo.lidas(), arquivo.validas(), arquivo.inseridas(), arquivo.atualizadas(),
                arquivo.existentes(), arquivo.rejeitadas(), arquivo.outrosTenants(), arquivo.erro());
    }

    private static Arquivo resultado(Path arquivo, String tipo, String hash, String status,
                                     Contagem c, String erro) {
        return new Arquivo(arquivo.getFileName().toString(), tipo, hash, status, c.lidas, c.validas,
                c.inseridas, 0, c.existentes, c.rejeitadas, c.outrosTenants, erro);
    }

    private Map<String, String> proprietarios(Path arquivo, String id) {
        var resultado = new HashMap<String, String>();
        var definicao = id.equals("project_id") ? definicao("PROJECTS") : definicao("EMPLOYEES");
        csv.ler(arquivo, definicao.cabecalho(), registro -> {
            if (resultado.put(registro.texto(id), registro.texto("company_id")) != null) {
                throw new CargaInicialException("Identificador duplicado em " + arquivo.getFileName());
            }
        });
        return resultado;
    }

    private void coletarReferencias(Path diretorio, String empresa, Set<String> ferramentas, Set<String> modelos) {
        for (var nome : List.of("approved_ai_tools.csv", "ai_licenses.csv", "ai_billing.csv",
                "ai_usage_logs.csv", "security_events.csv")) {
            var tipo = tipoPorNome(nome);
            var definicao = definicao(tipo);
            csv.ler(diretorio.resolve(nome), definicao.cabecalho(), registro -> {
                if (!empresa.equals(registro.texto("company_id"))) return;
                ferramentas.add(registro.texto("ai_tool_id"));
                var modelo = registro.opcional("model_id");
                if (modelo != null && !"NAO_ESPECIFICADO".equalsIgnoreCase(modelo)) modelos.add(modelo);
            });
        }
    }

    private static Decisao decidirEscopo(String tipo, CsvStreamingReader.Registro registro,
                                         String empresa, CargaInicialEscopo escopo) {
        var decisor = DECISORES_ESCOPO.get(tipo);
        return decisor == null ? decidirEmpresaExplicita(registro, empresa) : decisor.decidir(registro, empresa, escopo);
    }

    private static Map<String, DecisorEscopo> decisoresEscopo() {
        var mapa = new HashMap<String, DecisorEscopo>();
        mapa.put("AI_TOOLS", (r, e, s) -> decidirCatalogo(s.ferramentasReferenciadas(), r.texto("ai_tool_id")));
        mapa.put("AI_MODELS", (r, e, s) -> decidirCatalogo(s.modelosReferenciados(), r.texto("model_id")));
        mapa.put("ISSUES", CargaInicialDatasetJdbcAdapter::decidirProjetoEColaborador);
        mapa.put("PULL_REQUESTS", CargaInicialDatasetJdbcAdapter::decidirProjetoEColaborador);
        mapa.put("BUILDS", CargaInicialDatasetJdbcAdapter::decidirProjeto);
        mapa.put("DEPLOYMENTS", CargaInicialDatasetJdbcAdapter::decidirProjeto);
        return Map.copyOf(mapa);
    }

    private static Decisao decidirCatalogo(Set<String> referenciados, String id) {
        return referenciados.contains(id) ? Decisao.ACEITAR : Decisao.OUTRO_TENANT;
    }

    private static Decisao decidirProjetoEColaborador(CsvStreamingReader.Registro registro,
                                                       String empresa, CargaInicialEscopo escopo) {
        var projeto = escopo.empresasPorProjeto().get(registro.texto("project_id"));
        var colaborador = escopo.empresasPorColaborador().get(registro.texto("employee_id"));
        if (projeto == null || colaborador == null || !projeto.equals(colaborador)) return Decisao.REJEITAR;
        return empresa.equals(projeto) ? Decisao.ACEITAR : Decisao.OUTRO_TENANT;
    }

    private static Decisao decidirProjeto(CsvStreamingReader.Registro registro,
                                          String empresa, CargaInicialEscopo escopo) {
        var proprietario = escopo.empresasPorProjeto().get(registro.texto("project_id"));
        if (proprietario == null) return Decisao.REJEITAR;
        return empresa.equals(proprietario) ? Decisao.ACEITAR : Decisao.OUTRO_TENANT;
    }

    private static Decisao decidirEmpresaExplicita(CsvStreamingReader.Registro registro, String empresa) {
        return empresa.equals(registro.texto("company_id")) ? Decisao.ACEITAR : Decisao.OUTRO_TENANT;
    }

    private static Map<String, Function<CsvStreamingReader.Registro, String>> chavesNaturais() {
        var mapa = new HashMap<String, Function<CsvStreamingReader.Registro, String>>();
        mapa.put("COMPANIES", r -> r.texto("company_id"));
        mapa.put("DEPARTMENTS", r -> r.texto("department_id"));
        mapa.put("EMPLOYEES", r -> r.texto("employee_id"));
        mapa.put("PROJECTS", r -> r.texto("project_id"));
        mapa.put("AI_TOOLS", r -> r.texto("ai_tool_id"));
        mapa.put("AI_MODELS", r -> r.texto("model_id"));
        mapa.put("APPROVED_AI_TOOLS", r -> r.texto("company_id") + '|' + r.texto("ai_tool_id"));
        mapa.put("AI_LICENSES", r -> String.join("|", r.texto("company_id"), r.texto("employee_id"),
                r.texto("ai_tool_id"), r.texto("assigned_date")));
        mapa.put("AI_BUDGETS", r -> String.join("|", r.texto("company_id"), r.texto("cost_center"),
                r.texto("year"), r.texto("month")));
        mapa.put("AI_BILLING", r -> r.texto("billing_id"));
        mapa.put("TRAINING_RECORDS", r -> r.texto("training_id"));
        mapa.put("AI_USAGE_LOGS", r -> r.texto("usage_id"));
        mapa.put("SECURITY_EVENTS", r -> r.texto("event_id"));
        mapa.put("ISSUES", r -> r.texto("issue_id"));
        mapa.put("PULL_REQUESTS", r -> r.texto("pull_request_id"));
        mapa.put("BUILDS", r -> r.texto("build_id"));
        mapa.put("DEPLOYMENTS", r -> r.texto("deployment_id"));
        return Map.copyOf(mapa);
    }

    private static Map<String, MapeadorRegistro> mapeadores() {
        var mapa = new HashMap<String, MapeadorRegistro>();
        mapa.put("COMPANIES", (r, e) -> List.of(r.texto("company_id"), RotulosSinteticos.corrigir(r.texto("company_name")),
                RotulosSinteticos.corrigir(r.texto("industry")), RotulosSinteticos.corrigir(r.texto("company_size")),
                inteiro(r, "employee_count")));
        mapa.put("DEPARTMENTS", (r, e) -> {
            var nome = RotulosSinteticos.corrigir(r.texto("department_name"));
            return List.of(r.texto("department_id"), e, nome, normalizarNomeDepartamento(nome));
        });
        mapa.put("EMPLOYEES", CargaInicialDatasetJdbcAdapter::mapearColaborador);
        mapa.put("PROJECTS", (r, e) -> List.of(r.texto("project_id"), e, r.texto("project_name"),
                r.texto("project_type"), data(r, "start_date"), r.texto("status")));
        mapa.put("AI_TOOLS", (r, e) -> mapearFerramenta(r));
        mapa.put("AI_MODELS", (r, e) -> mapearModelo(r));
        mapa.put("APPROVED_AI_TOOLS", (r, e) -> List.of(e, r.texto("ai_tool_id"),
                r.texto("approval_status"), data(r, "approval_date")));
        mapa.put("AI_LICENSES", (r, e) -> lista(e, r.texto("employee_id"), r.texto("ai_tool_id"),
                r.texto("license_type"), data(r, "assigned_date"), dataOpcional(r, "expiration_date"),
                r.texto("license_status")));
        mapa.put("AI_BUDGETS", (r, e) -> List.of(e, r.texto("cost_center"), inteiro(r, "year"),
                inteiro(r, "month"), decimal(r, "budget_amount")));
        mapa.put("AI_BILLING", CargaInicialDatasetJdbcAdapter::mapearFaturamento);
        mapa.put("TRAINING_RECORDS", CargaInicialDatasetJdbcAdapter::mapearTreinamento);
        mapa.put("AI_USAGE_LOGS", CargaInicialDatasetJdbcAdapter::mapearUso);
        mapa.put("SECURITY_EVENTS", (r, e) -> List.of(r.texto("event_id"), e, r.texto("employee_id"),
                dataHora(r, "timestamp"), r.texto("ai_tool_id"), r.texto("event_type"),
                r.texto("severity"), r.texto("policy_id"), r.texto("action_taken")));
        mapa.put("ISSUES", (r, e) -> lista(r.texto("issue_id"), e, r.texto("project_id"),
                r.texto("employee_id"), r.texto("issue_type"), r.texto("priority"),
                dataHora(r, "created_at"), dataHoraOpcional(r, "closed_at"), r.texto("status")));
        mapa.put("PULL_REQUESTS", CargaInicialDatasetJdbcAdapter::mapearPullRequest);
        mapa.put("BUILDS", (r, e) -> List.of(r.texto("build_id"), e, r.texto("project_id"),
                dataHora(r, "timestamp"), r.texto("status"), inteiro(r, "duration"),
                inteiro(r, "tests_executed"), inteiro(r, "tests_failed")));
        mapa.put("DEPLOYMENTS", (r, e) -> List.of(r.texto("deployment_id"), e, r.texto("project_id"),
                dataHora(r, "timestamp"), r.texto("environment"), r.texto("status")));
        return Map.copyOf(mapa);
    }

    private static List<Object> mapear(String tipo, CsvStreamingReader.Registro r, String empresa) {
        var mapeador = MAPEADORES.get(tipo);
        if (mapeador == null) throw new CargaInicialException("Tipo não suportado: " + tipo);
        return mapeador.mapear(r, empresa);
    }

    private static List<Object> mapearColaborador(CsvStreamingReader.Registro r, String empresa) {
        bool(r, "usa_ia");
        return lista(r.texto("employee_id"), empresa, r.texto("department_id"),
                RotulosSinteticos.corrigir(r.texto("seniority")), data(r, "hire_date"),
                NormalizadorBaseTratada.normalizarCentroCusto(r.opcional("cost_center")), bool(r, "active"));
    }

    private static List<Object> mapearFerramenta(CsvStreamingReader.Registro r) {
        var assinatura = NormalizadorBaseTratada.derivarAssinatura(r.texto("licensing_type"));
        if (assinatura != bool(r, "is_subscription")) throw new CargaInicialException("is_subscription divergente");
        return List.of(r.texto("ai_tool_id"), r.texto("tool_name"), r.texto("provider"),
                r.texto("tool_category"), r.texto("licensing_type"));
    }

    private static List<Object> mapearModelo(CsvStreamingReader.Registro r) {
        var cobranca = r.texto("tipo_cobranca");
        return lista(r.texto("model_id"), r.texto("ai_tool_id"), r.texto("model_name"),
                r.texto("model_family"),
                NormalizadorBaseTratada.normalizarPrecoPorMilTokens(r.opcional("input_price_usd_per_1k_tokens"), cobranca),
                NormalizadorBaseTratada.normalizarPrecoPorMilTokens(r.opcional("output_price_usd_per_1k_tokens"), cobranca));
    }

    private static List<Object> mapearFaturamento(CsvStreamingReader.Registro r, String empresa) {
        var normalizado = NormalizadorBaseTratada.normalizarFaturamento(r.opcional("model_id"),
                r.opcional("cost_center"), r.texto("total_cost_original"), r.texto("currency_original"),
                r.texto("total_cost_usd"));
        validarFaturamentoTratado(r, normalizado.custoOriginal(), normalizado.custoNormalizadoUsd());
        return lista(r.texto("billing_id"), empresa, data(r, "billing_month"),
                r.texto("provider"), r.texto("ai_tool_id"), normalizado.modeloId(), normalizado.centroCusto(),
                decimal(r, "usage_quantity"), normalizado.custoNormalizadoUsd(), "USD");
    }

    private static void validarFaturamentoTratado(CsvStreamingReader.Registro r,
                                                   BigDecimal original, BigDecimal usd) {
        if (!"USD".equalsIgnoreCase(r.texto("currency"))) {
            throw new CargaInicialException("currency deve estar normalizada em USD na linha " + r.linha());
        }
        if (decimal(r, "total_cost").compareTo(usd) != 0
                || decimal(r, "amount_normalized").compareTo(usd) != 0) {
            throw new CargaInicialException("Valores normalizados divergentes na linha " + r.linha());
        }
        var cambio = decimal(r, "exchange_rate_to_usd");
        if (cambio.signum() < 0 || original.multiply(cambio).compareTo(usd) != 0) {
            throw new CargaInicialException("Conversão cambial divergente na linha " + r.linha());
        }
    }

    private static List<Object> mapearTreinamento(CsvStreamingReader.Registro r, String empresa) {
        var capturada = bool(r, "score_available");
        var nota = capturada ? NormalizadorBaseTratada.normalizarNotaTreinamento(
                r.opcional("score"), r.texto("completion_status")) : null;
        return lista(r.texto("training_id"), r.texto("employee_id"), empresa, r.texto("course_name"),
                r.texto("course_category"), data(r, "enrollment_date"), dataOpcional(r, "completion_date"),
                r.texto("completion_status"), nota, decimal(r, "duration_hours"));
    }

    private static List<Object> mapearUso(CsvStreamingReader.Registro r, String empresa) {
        var latencia = NormalizadorBaseTratada.normalizarLatenciaMs(r.opcional("latency_ms"));
        if (bool(r, "latency_available") != (latencia != null)) throw new CargaInicialException("latency_available divergente");
        return lista(r.texto("usage_id"), dataHora(r, "timestamp"), r.texto("employee_id"), empresa,
                r.texto("department_id"), r.texto("ai_tool_id"), r.texto("model_id"), r.texto("application"),
                inteiro(r, "request_count"), longo(r, "input_tokens"), longo(r, "output_tokens"), latencia,
                r.texto("request_status"), r.opcional("project_id"),
                NormalizadorBaseTratada.normalizarCentroCusto(r.opcional("cost_center")));
    }

    private static List<Object> mapearPullRequest(CsvStreamingReader.Registro r, String empresa) {
        var revisoes = NormalizadorBaseTratada.normalizarQuantidadeRevisoes(
                r.opcional("review_count"), bool(r, "review_count_available"));
        return lista(r.texto("pull_request_id"), empresa, r.texto("project_id"), r.texto("employee_id"),
                dataHora(r, "created_at"), dataHoraOpcional(r, "merged_at"), r.texto("status"),
                inteiro(r, "files_changed"), inteiro(r, "additions"), inteiro(r, "deletions"), revisoes);
    }

    private void carregarDepartamentosAprovados(Path arquivo, String empresa) {
        var definicao = definicao("APPROVED_AI_TOOLS");
        csv.ler(arquivo, definicao.cabecalho(), r -> {
            if (!empresa.equals(r.texto("company_id"))) return;
            var aprovadoId = jdbc.queryForObject("""
                    SELECT approved_ai_tool_id FROM approved_ai_tools WHERE company_id = ? AND ai_tool_id = ?
                    """, Long.class, empresa, r.texto("ai_tool_id"));
            var permitidos = r.opcional("allowed_departments");
            var departamentos = departamentosPermitidos(empresa, permitidos);
            var existentes = Set.copyOf(jdbc.queryForList("""
                    SELECT department_id FROM approved_ai_tool_departments
                    WHERE approved_ai_tool_id = ? AND company_id = ?
                    """, String.class, aprovadoId, empresa));
            if (!existentes.isEmpty() && !existentes.equals(departamentos)) {
                throw new CargaInicialException("Departamentos aprovados divergem do conteúdo já persistido.");
            }
            for (var departamento : departamentos) {
                jdbc.update("""
                        INSERT INTO approved_ai_tool_departments (approved_ai_tool_id, company_id, department_id)
                        VALUES (?, ?, ?) ON CONFLICT (approved_ai_tool_id, department_id) DO NOTHING
                        """, aprovadoId, empresa, departamento);
            }
        });
    }

    private Set<String> departamentosPermitidos(String empresa, String permitidos) {
        if (permitidos == null) return Set.of();
        if ("TODOS OS DEPARTAMENTOS".equalsIgnoreCase(permitidos)) {
            return Set.copyOf(jdbc.queryForList("SELECT department_id FROM departments WHERE company_id = ?",
                    String.class, empresa));
        }
        return Arrays.stream(permitidos.split(";"))
                .map(String::trim).map(nome -> departamentoPorNome(empresa, nome)).collect(java.util.stream.Collectors.toSet());
    }

    private String departamentoPorNome(String empresa, String nome) {
        var ids = jdbc.queryForList("""
                SELECT department_id FROM departments
                WHERE company_id = ? AND UPPER(department_name) IN (UPPER(?), UPPER(?))
                """, String.class, empresa, nome, RotulosSinteticos.corrigir(nome));
        if (ids.size() != 1) throw new CargaInicialException("Departamento aprovado inexistente ou ambíguo: " + nome);
        return ids.getFirst();
    }

    private static int inteiro(CsvStreamingReader.Registro r, String campo) {
        try { return Integer.parseInt(r.texto(campo)); }
        catch (NumberFormatException e) { throw new CargaInicialException(campo + " inválido na linha " + r.linha()); }
    }

    private static long longo(CsvStreamingReader.Registro r, String campo) {
        try { return Long.parseLong(r.texto(campo)); }
        catch (NumberFormatException e) { throw new CargaInicialException(campo + " inválido na linha " + r.linha()); }
    }

    private static BigDecimal decimal(CsvStreamingReader.Registro r, String campo) {
        try { return new BigDecimal(r.texto(campo)); }
        catch (NumberFormatException e) { throw new CargaInicialException(campo + " inválido na linha " + r.linha()); }
    }

    private static LocalDate data(CsvStreamingReader.Registro r, String campo) {
        try { return LocalDate.parse(r.texto(campo)); }
        catch (RuntimeException e) { throw new CargaInicialException(campo + " inválido na linha " + r.linha()); }
    }

    private static LocalDate dataOpcional(CsvStreamingReader.Registro r, String campo) {
        return r.opcional(campo) == null ? null : data(r, campo);
    }

    private static LocalDateTime dataHora(CsvStreamingReader.Registro r, String campo) {
        try { return LocalDateTime.parse(r.texto(campo), DATA_HORA); }
        catch (RuntimeException e) { throw new CargaInicialException(campo + " inválido na linha " + r.linha()); }
    }

    private static LocalDateTime dataHoraOpcional(CsvStreamingReader.Registro r, String campo) {
        return r.opcional(campo) == null ? null : dataHora(r, campo);
    }

    private static boolean bool(CsvStreamingReader.Registro r, String campo) {
        var valor = r.texto(campo);
        if (!Set.of("true", "false").contains(valor.toLowerCase(java.util.Locale.ROOT))) {
            throw new CargaInicialException(campo + " inválido na linha " + r.linha());
        }
        return Boolean.parseBoolean(valor);
    }

    private static List<Object> lista(Object... valores) {
        return Arrays.asList(valores);
    }

    private static Definicao definicao(String tipo) {
        var definicao = DEFINICOES.get(tipo);
        if (definicao == null) throw new CargaInicialException("Tipo de carga desconhecido: " + tipo);
        return definicao;
    }

    private static String tipoPorNome(String nome) {
        return DEFINICOES.values().stream().filter(d -> d.nome().equals(nome)).findFirst().orElseThrow().tipo();
    }

    private static String limitar(String valor, int maximo) {
        return valor == null ? null : valor.substring(0, Math.min(maximo, valor.length()));
    }

    private static Map<String, Definicao> definicoes() {
        var mapa = new LinkedHashMap<String, Definicao>();
        adicionar(mapa, "COMPANIES", "companies.csv", "companies",
                cols("company_id", "company_name", "industry", "company_size", "employee_count"),
                cols("company_id"), cols("company_id", "company_name", "industry", "company_size", "employee_count"),
                "SELECT COUNT(*) FROM companies WHERE company_id = ?");
        adicionar(mapa, "DEPARTMENTS", "departments.csv", "departments",
                cols("department_id", "company_id", "department_name", "department_name_normalized"), cols("department_id"),
                cols("department_id", "company_id", "department_name"), "SELECT COUNT(*) FROM departments WHERE company_id = ?");
        adicionar(mapa, "EMPLOYEES", "employees.csv", "employees",
                cols("employee_id", "company_id", "department_id", "seniority", "hire_date", "cost_center", "active", "job_role_id"),
                cols("employee_id"), cols("employee_id", "company_id", "department_id", "job_role", "seniority", "hire_date", "cost_center", "active", "usa_ia"),
                "SELECT COUNT(*) FROM employees WHERE company_id = ?");
        adicionar(mapa, "PROJECTS", "projects.csv", "projects",
                cols("project_id", "company_id", "project_name", "project_type", "start_date", "status"), cols("project_id"),
                cols("project_id", "company_id", "project_name", "project_type", "start_date", "status"), "SELECT COUNT(*) FROM projects WHERE company_id = ?");
        adicionar(mapa, "AI_TOOLS", "ai_tools.csv", "ai_tools",
                cols("ai_tool_id", "tool_name", "provider", "tool_category", "licensing_type"), cols("ai_tool_id"),
                cols("ai_tool_id", "tool_name", "provider", "tool_category", "licensing_type", "is_subscription"),
                "SELECT COUNT(*) FROM ai_tools WHERE ? IS NOT NULL");
        adicionar(mapa, "AI_MODELS", "ai_models.csv", "ai_models",
                cols("model_id", "ai_tool_id", "model_name", "model_family", "input_price_usd_per_1k_tokens", "output_price_usd_per_1k_tokens"), cols("model_id"),
                cols("model_id", "ai_tool_id", "model_name", "model_family", "input_price_usd_per_1k_tokens", "output_price_usd_per_1k_tokens", "tipo_cobranca"),
                "SELECT COUNT(*) FROM ai_models WHERE ? IS NOT NULL");
        adicionar(mapa, "APPROVED_AI_TOOLS", "approved_ai_tools.csv", "approved_ai_tools",
                cols("company_id", "ai_tool_id", "approval_status", "approval_date"), cols("company_id", "ai_tool_id"),
                cols("company_id", "ai_tool_id", "approval_status", "approval_date", "allowed_departments"), "SELECT COUNT(*) FROM approved_ai_tools WHERE company_id = ?");
        adicionar(mapa, "AI_LICENSES", "ai_licenses.csv", "ai_licenses",
                cols("company_id", "employee_id", "ai_tool_id", "license_type", "assigned_date", "expiration_date", "license_status"),
                cols("company_id", "employee_id", "ai_tool_id", "assigned_date"),
                cols("company_id", "employee_id", "ai_tool_id", "license_type", "assigned_date", "expiration_date", "license_status"), "SELECT COUNT(*) FROM ai_licenses WHERE company_id = ?");
        adicionar(mapa, "AI_BUDGETS", "ai_budgets.csv", "ai_budgets",
                cols("company_id", "cost_center", "budget_year", "budget_month", "budget_amount"), cols("company_id", "cost_center", "budget_year", "budget_month"),
                cols("company_id", "cost_center", "year", "month", "budget_amount"), "SELECT COUNT(*) FROM ai_budgets WHERE company_id = ?");
        adicionar(mapa, "AI_BILLING", "ai_billing.csv", "ai_billing",
                cols("billing_id", "company_id", "billing_month", "provider", "ai_tool_id", "model_id", "cost_center", "usage_quantity", "total_cost", "currency"), cols("billing_id"),
                cols("billing_id", "company_id", "billing_month", "provider", "ai_tool_id", "model_id", "cost_center", "usage_quantity", "total_cost", "currency", "total_cost_original", "currency_original", "exchange_rate_to_usd", "total_cost_usd", "amount_normalized"), "SELECT COUNT(*) FROM ai_billing WHERE company_id = ?");
        adicionar(mapa, "TRAINING_RECORDS", "training_records.csv", "training_records",
                cols("training_id", "employee_id", "company_id", "course_name", "course_category", "enrollment_date", "completion_date", "completion_status", "score", "duration_hours"), cols("training_id"),
                cols("training_id", "employee_id", "company_id", "course_name", "course_category", "enrollment_date", "completion_date", "completion_status", "score", "duration_hours", "score_available"), "SELECT COUNT(*) FROM training_records WHERE company_id = ?");
        adicionar(mapa, "AI_USAGE_LOGS", "ai_usage_logs.csv", "ai_usage_logs",
                cols("usage_id", "occurred_at", "employee_id", "company_id", "department_id", "ai_tool_id", "model_id", "application", "request_count", "input_tokens", "output_tokens", "latency_ms", "request_status", "project_id", "cost_center"), cols("usage_id"),
                cols("usage_id", "timestamp", "employee_id", "company_id", "department_id", "ai_tool_id", "model_id", "application", "request_count", "input_tokens", "output_tokens", "latency_ms", "request_status", "project_id", "cost_center", "latency_available"), "SELECT COUNT(*) FROM ai_usage_logs WHERE company_id = ?");
        adicionar(mapa, "SECURITY_EVENTS", "security_events.csv", "security_events",
                cols("event_id", "company_id", "employee_id", "occurred_at", "ai_tool_id", "event_type", "severity", "policy_id", "action_taken"), cols("event_id"),
                cols("event_id", "company_id", "employee_id", "timestamp", "ai_tool_id", "event_type", "severity", "policy_id", "action_taken"), "SELECT COUNT(*) FROM security_events WHERE company_id = ?");
        adicionar(mapa, "ISSUES", "issues.csv", "issues",
                cols("issue_id", "company_id", "project_id", "employee_id", "issue_type", "priority", "created_at", "closed_at", "status"), cols("issue_id"),
                cols("issue_id", "project_id", "employee_id", "issue_type", "priority", "created_at", "closed_at", "status"), "SELECT COUNT(*) FROM issues WHERE company_id = ?");
        adicionar(mapa, "PULL_REQUESTS", "pull_requests.csv", "pull_requests",
                cols("pull_request_id", "company_id", "project_id", "employee_id", "created_at", "merged_at", "status", "files_changed", "additions", "deletions", "review_count"), cols("pull_request_id"),
                cols("pull_request_id", "project_id", "employee_id", "created_at", "merged_at", "status", "files_changed", "additions", "deletions", "review_count", "review_count_available"), "SELECT COUNT(*) FROM pull_requests WHERE company_id = ?");
        adicionar(mapa, "BUILDS", "builds.csv", "builds",
                cols("build_id", "company_id", "project_id", "occurred_at", "status", "duration_seconds", "tests_executed", "tests_failed"), cols("build_id"),
                cols("build_id", "project_id", "timestamp", "status", "duration", "tests_executed", "tests_failed"), "SELECT COUNT(*) FROM builds WHERE company_id = ?");
        adicionar(mapa, "DEPLOYMENTS", "deployments.csv", "deployments",
                cols("deployment_id", "company_id", "project_id", "occurred_at", "environment", "status"), cols("deployment_id"),
                cols("deployment_id", "project_id", "timestamp", "environment", "status"), "SELECT COUNT(*) FROM deployments WHERE company_id = ?");
        return Map.copyOf(mapa);
    }

    private static void adicionar(Map<String, Definicao> mapa, String tipo, String nome, String tabela,
                                  List<String> colunas, List<String> chaves, List<String> cabecalho, String contagem) {
        mapa.put(tipo, new Definicao(tipo, nome, cabecalho, sql(tabela, colunas, chaves), contagem));
    }

    private static String sql(String tabela, List<String> colunas, List<String> chaves) {
        var campos = String.join(", ", colunas);
        var parametros = String.join(", ", java.util.Collections.nCopies(colunas.size(), "?"));
        var igualdade = colunas.stream().map(c -> tabela + "." + c + " IS NOT DISTINCT FROM EXCLUDED." + c)
                .reduce((a, b) -> a + " AND " + b).orElseThrow();
        return "INSERT INTO " + tabela + " (" + campos + ") VALUES (" + parametros + ") ON CONFLICT ("
                + String.join(", ", chaves) + ") DO UPDATE SET " + chaves.getFirst() + " = EXCLUDED."
                + chaves.getFirst() + " WHERE " + igualdade;
    }

    private static List<String> cols(String... valores) { return List.of(valores); }

    private static String normalizarNomeDepartamento(String nome) {
        return nome.trim().toLowerCase(Locale.ROOT);
    }

    private enum Decisao { ACEITAR, OUTRO_TENANT, REJEITAR }

    @FunctionalInterface
    private interface MapeadorRegistro {
        List<Object> mapear(CsvStreamingReader.Registro registro, String empresa);
    }

    @FunctionalInterface
    private interface DecisorEscopo {
        Decisao decidir(CsvStreamingReader.Registro registro, String empresa, CargaInicialEscopo escopo);
    }

    private record Definicao(String tipo, String nome, List<String> cabecalho, String sql, String sqlContagem) { }

    private static final class Contagem {
        private long lidas;
        private long validas;
        private long inseridas;
        private long existentes;
        private long rejeitadas;
        private long outrosTenants;
    }
}
