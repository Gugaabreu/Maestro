package espm.qsoftaigovernance.governanca.application.internal;

import espm.qsoftaigovernance.governanca.application.AlertaFinOps;
import espm.qsoftaigovernance.governanca.application.AvaliarAlertasFinOpsUseCase;
import espm.qsoftaigovernance.governanca.application.CategoriaAlertaFinOps;
import espm.qsoftaigovernance.governanca.application.SeveridadeAlertaFinOps;
import espm.qsoftaigovernance.governanca.application.spi.AlertaFinOpsRepository;
import espm.qsoftaigovernance.governanca.application.spi.DadosAvaliacaoFinOpsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class AvaliarAlertasFinOpsService implements AvaliarAlertasFinOpsUseCase {
    private final DadosAvaliacaoFinOpsRepository dados;
    private final AlertaFinOpsRepository alertas;
    private final Clock clock;

    public AvaliarAlertasFinOpsService(
            DadosAvaliacaoFinOpsRepository dados, AlertaFinOpsRepository alertas, Clock clock
    ) {
        this.dados = dados;
        this.alertas = alertas;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void avaliarTodasAsEmpresas() {
        dados.listarEmpresas().forEach(this::avaliarEmpresa);
    }

    @Override
    @Transactional
    public void avaliarEmpresa(String empresaId) {
        var hoje = LocalDate.now(clock);
        var periodo = YearMonth.from(hoje);
        avaliarOrcamentos(empresaId, periodo);
        avaliarLicencas(empresaId, hoje);
        if (hoje.isAfter(quintoDiaUtil(periodo))) avaliarFaturas(empresaId, periodo);
    }

    private void avaliarOrcamentos(String empresaId, YearMonth periodo) {
        for (var item : dados.listarOrcamentos(empresaId, periodo)) {
            if (item.limite().signum() <= 0 && item.consumido().signum() <= 0) continue;
            var percentual = item.limite().signum() == 0
                    ? new java.math.BigDecimal("100.00")
                    : item.consumido().multiply(new java.math.BigDecimal("100"))
                    .divide(item.limite(), 2, RoundingMode.HALF_UP);
            if (percentual.compareTo(new java.math.BigDecimal("70")) < 0) continue;
            var severidade = percentual.compareTo(new java.math.BigDecimal("90")) >= 0
                    ? SeveridadeAlertaFinOps.CRITICO : SeveridadeAlertaFinOps.AVISO;
            registrar(new AlertaFinOpsRepository.Condicao(
                    empresaId, periodo.toString(), CategoriaAlertaFinOps.ORCAMENTO, severidade,
                    severidade == SeveridadeAlertaFinOps.CRITICO
                            ? "Orçamento próximo ou acima do limite crítico" : "Orçamento requer atenção",
                    "O consumo acumulado atingiu " + percentual.toPlainString() + "% do orçamento do centro de custo.",
                    List.of(
                            evidencia("valorConsumido", "Valor consumido", item.consumido().setScale(2, RoundingMode.HALF_UP).toPlainString(), "BRL"),
                            evidencia("limiteOrcamento", "Limite do orçamento", item.limite().setScale(2, RoundingMode.HALF_UP).toPlainString(), "BRL"),
                            evidencia("percentualConsumido", "Percentual consumido", percentual.toPlainString(), "%"),
                            evidencia("centroCusto", "Centro de custo", item.centroCusto(), null)
                    ),
                    "Revisar o consumo previsto e as despesas do centro de custo.",
                    "budget:" + item.id() + ":" + periodo
            ));
        }
    }

    private void avaliarLicencas(String empresaId, LocalDate hoje) {
        for (var item : dados.listarLicencasComVencimentoAte(empresaId, hoje.plusDays(30))) {
            var dias = ChronoUnit.DAYS.between(hoje, item.expiracao());
            var severidade = dias <= 5 ? SeveridadeAlertaFinOps.CRITICO : SeveridadeAlertaFinOps.AVISO;
            var causa = dias < 0
                    ? "A licença venceu há " + Math.abs(dias) + " dia(s) e permanece ativa."
                    : "A licença vencerá em " + dias + " dia(s).";
            registrar(new AlertaFinOpsRepository.Condicao(
                    empresaId, YearMonth.from(item.expiracao()).toString(), CategoriaAlertaFinOps.LICENCA,
                    severidade, dias < 0 ? "Licença expirada" : "Licença próxima do vencimento", causa,
                    List.of(
                            evidencia("ferramenta", "Ferramenta", item.ferramentaNome(), null),
                            evidencia("dataExpiracao", "Data de expiração", item.expiracao().toString(), null),
                            evidencia("diasParaExpiracao", "Dias para expiração", Long.toString(dias), "dias")
                    ),
                    "Renovar ou desativar a licença após validar a necessidade de uso.",
                    "license:" + item.id() + ":" + item.expiracao()
            ));
        }
    }

    private void avaliarFaturas(String empresaId, YearMonth periodo) {
        for (var provedor : dados.listarProvedoresEsperados(empresaId, periodo.minusMonths(1))) {
            if (dados.possuiFatura(empresaId, provedor, periodo)) continue;
            registrar(new AlertaFinOpsRepository.Condicao(
                    empresaId, periodo.toString(), CategoriaAlertaFinOps.FATURA_AUSENTE,
                    SeveridadeAlertaFinOps.AVISO, "Fatura mensal não identificada",
                    "Nenhuma fatura do fornecedor esperado foi encontrada após o quinto dia útil do mês.",
                    List.of(
                            evidencia("fornecedor", "Fornecedor", provedor, null),
                            evidencia("competenciaEsperada", "Competência esperada", periodo.toString(), null)
                    ), "Confirmar o recebimento da fatura com o fornecedor.",
                    "invoice:" + java.util.UUID.nameUUIDFromBytes(
                            provedor.toLowerCase(java.util.Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.UTF_8)
                    ) + ":" + periodo
            ));
        }
    }

    private void registrar(AlertaFinOpsRepository.Condicao condicao) {
        alertas.registrar(condicao, clock.instant());
    }

    private static AlertaFinOps.Evidencia evidencia(String chave, String rotulo, String valor, String unidade) {
        return new AlertaFinOps.Evidencia(chave, rotulo, valor, unidade);
    }

    static LocalDate quintoDiaUtil(YearMonth periodo) {
        var data = periodo.atDay(1);
        var uteis = 0;
        while (true) {
            if (data.getDayOfWeek() != DayOfWeek.SATURDAY && data.getDayOfWeek() != DayOfWeek.SUNDAY) uteis++;
            if (uteis == 5) return data;
            data = data.plusDays(1);
        }
    }
}
