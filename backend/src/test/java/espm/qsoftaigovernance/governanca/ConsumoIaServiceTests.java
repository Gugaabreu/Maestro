package espm.qsoftaigovernance.governanca;

import espm.qsoftaigovernance.governanca.application.RegistrarConsumoIaCommand;
import espm.qsoftaigovernance.governanca.application.ConsumoIaDuplicadoException;
import espm.qsoftaigovernance.governanca.application.ConsumoIaInvalidoException;
import espm.qsoftaigovernance.governanca.application.ConsultaConsumoIaInvalidaException;
import espm.qsoftaigovernance.governanca.application.PaginaConsumoIa;
import espm.qsoftaigovernance.governanca.application.internal.ConsultarConsumoIaService;
import espm.qsoftaigovernance.governanca.application.internal.RegistrarConsumoIaService;
import espm.qsoftaigovernance.governanca.application.spi.PaginaRegistroConsumoIa;
import espm.qsoftaigovernance.governanca.application.spi.RegistroConsumoIaRepository;
import espm.qsoftaigovernance.governanca.domain.RegistroConsumoIa;
import espm.qsoftaigovernance.governanca.domain.RegistroConsumoIaId;
import espm.qsoftaigovernance.governanca.domain.StatusConsumoIa;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ConsumoIaServiceTests {

    private static final LocalDateTime INSTANTE_BASE = LocalDateTime.of(2026, 4, 8, 11, 9, 7);

    @Test
    void registraConsumoValidadoAtravesDaPortaDePersistencia() {
        var repository = new RegistroConsumoIaRepositoryEmMemoria();
        var service = new RegistrarConsumoIaService(repository);

        var resultado = service.registrar(comando(" USAGE-1 ", " EMPRESA-1 ", INSTANTE_BASE));

        assertThat(resultado.id()).isEqualTo("USAGE-1");
        assertThat(resultado.empresaId()).isEqualTo("EMPRESA-1");
        assertThat(resultado.aplicacao()).isEqualTo("Extensão VSCode");
        assertThat(resultado.projetoId()).isNull();
        assertThat(repository.buscarPorIdEEmpresa(
                new RegistroConsumoIaId("USAGE-1"),
                "EMPRESA-1"
        )).isPresent();
    }

    @Test
    void rejeitaComandoNuloOuIdentificadorDuplicado() {
        var repository = new RegistroConsumoIaRepositoryEmMemoria();
        var service = new RegistrarConsumoIaService(repository);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.registrar(null))
                .withMessage("Os dados do consumo de IA são obrigatórios");

        service.registrar(comando("USAGE-1", "EMPRESA-1", INSTANTE_BASE));

        assertThatThrownBy(
                () -> service.registrar(comando("USAGE-1", "EMPRESA-1", INSTANTE_BASE))
        )
                .isInstanceOf(ConsumoIaDuplicadoException.class)
                .hasMessage("Já existe um consumo de IA com o identificador USAGE-1");
    }

    @Test
    void rejeitaQuantidadesOuLatenciaNegativas() {
        var repository = new RegistroConsumoIaRepositoryEmMemoria();
        var service = new RegistrarConsumoIaService(repository);
        var base = comando("USAGE-1", "EMPRESA-1", INSTANTE_BASE);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.registrar(copiarComMetricas(base, -1, 10L, 20L, BigDecimal.TEN)))
                .withMessage("A quantidade de requisições não pode ser negativa");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.registrar(copiarComMetricas(base, 1, -1L, 20L, BigDecimal.TEN)))
                .withMessage("A quantidade de tokens de entrada não pode ser negativa");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.registrar(copiarComMetricas(base, 1, 10L, 20L, BigDecimal.valueOf(-1))))
                .withMessage("A latência não pode ser negativa");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.registrar(copiarComMetricas(base, 1, 10L, -1L, BigDecimal.TEN)))
                .withMessage("A quantidade de tokens de saída não pode ser negativa");
    }

    @Test
    void validaStatusEPrecisaoDaLatencia() {
        var repository = new RegistroConsumoIaRepositoryEmMemoria();
        var service = new RegistrarConsumoIaService(repository);
        var base = comando("USAGE-1", "EMPRESA-1", INSTANTE_BASE);

        assertThat(StatusConsumoIa.de(" success ")).isEqualTo(StatusConsumoIa.SUCESSO);
        assertThat(StatusConsumoIa.de("ERROR")).isEqualTo(StatusConsumoIa.ERRO);
        assertThat(StatusConsumoIa.de("rate_limited")).isEqualTo(StatusConsumoIa.LIMITE_DE_TAXA);
        assertThat(StatusConsumoIa.de("timeout")).isEqualTo(StatusConsumoIa.TEMPO_ESGOTADO);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> StatusConsumoIa.de("sucess"))
                .withMessage("Status de consumo de IA inválido: sucess");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.registrar(copiarComStatus(base, "sucess")))
                .withMessage("Status de consumo de IA inválido: sucess");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.registrar(copiarComMetricas(
                        base, 1, 10L, 20L, new BigDecimal("1.0001")
                )))
                .withMessage("A latência deve possuir no máximo 3 casas decimais");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.registrar(copiarComMetricas(
                        base, 1, 10L, 20L, new BigDecimal("1000000000.000")
                )))
                .withMessage("A latência deve ser menor ou igual a 999999999.999 ms");

        var resultado = service.registrar(copiarComMetricas(
                base, 1, 10L, 20L, new BigDecimal("999999999.999")
        ));
        assertThat(resultado.latenciaMs()).isEqualByComparingTo("999999999.999");
    }

    @ParameterizedTest
    @ValueSource(strings = {"1e100000000", "1e-100000000", "1e2147483647", "1e-2147483647"})
    void rejeitaExpoentesExtremosAntesDeExpandirEscala(String valor) {
        var repository = new RegistroConsumoIaRepositoryEmMemoria();
        var service = new RegistrarConsumoIaService(repository);
        var base = comando("USAGE-EXPOENTE", "EMPRESA-1", INSTANTE_BASE);
        var latencia = new BigDecimal(valor) {
            @Override
            public BigDecimal setScale(int escala, RoundingMode arredondamento) {
                // Detecta regressão sem executar a expansão potencialmente cara.
                throw new AssertionError("Um valor inválido não deve chegar à expansão de escala");
            }
        };

        assertThatThrownBy(() -> service.registrar(copiarComMetricas(base, 1, 10L, 20L, latencia)))
                .isInstanceOf(ConsumoIaInvalidoException.class);
        assertThat(repository.registros).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1e2", "1.230000", "0e100000000", "0e-100000000", "999999999.9990"})
    void preservaNotacaoCientificaValidaEZerosFinais(String valor) {
        var service = new RegistrarConsumoIaService(new RegistroConsumoIaRepositoryEmMemoria());
        var base = comando("USAGE-VALIDO", "EMPRESA-1", INSTANTE_BASE);
        var resultado = service.registrar(copiarComMetricas(base, 1, 10L, 20L, new BigDecimal(valor)));
        assertThat(resultado.latenciaMs()).isEqualByComparingTo(new BigDecimal(valor));
        assertThat(resultado.latenciaMs().scale()).isEqualTo(3);
    }

    @Test
    void naoConverteErroDoRepositorioEmValidacaoDeConsumo() {
        var repository = new RegistroConsumoIaRepositoryEmMemoria();
        repository.falha = new IllegalArgumentException("Falha interna do adaptador");
        var service = new RegistrarConsumoIaService(repository);
        assertThatThrownBy(() -> service.registrar(comando("USAGE-1", "EMPRESA-1", INSTANTE_BASE)))
                .isSameAs(repository.falha)
                .isNotInstanceOf(ConsumoIaInvalidoException.class);
    }

    @Test
    void aceitaTelemetriaECentroDeCustoAusentes() {
        var repository = new RegistroConsumoIaRepositoryEmMemoria();
        var service = new RegistrarConsumoIaService(repository);
        var base = comando("USAGE-SEM-TELEMETRIA", "EMPRESA-1", INSTANTE_BASE);

        var resultado = service.registrar(new RegistrarConsumoIaCommand(
                base.id(),
                base.ocorridoEm(),
                base.colaboradorId(),
                base.empresaId(),
                base.departamentoId(),
                base.ferramentaId(),
                base.modeloId(),
                base.aplicacao(),
                base.quantidadeRequisicoes(),
                base.tokensEntrada(),
                base.tokensSaida(),
                null,
                "error",
                base.projetoId(),
                " "
        ));

        assertThat(resultado.latenciaMs()).isNull();
        assertThat(resultado.centroCusto()).isNull();
    }

    @Test
    void consultaRegistroPorIdentificador() {
        var repository = new RegistroConsumoIaRepositoryEmMemoria();
        var gravacao = new RegistrarConsumoIaService(repository);
        var consulta = new ConsultarConsumoIaService(repository);
        gravacao.registrar(comando("USAGE-1", "EMPRESA-1", INSTANTE_BASE));

        var encontrado = consulta.consultarPorId("EMPRESA-1", "USAGE-1");

        assertThat(encontrado).isPresent();
        assertThat(encontrado.orElseThrow().tokensEntrada()).isEqualTo(1_526);
        assertThat(consulta.consultarPorId("EMPRESA-1", "INEXISTENTE")).isEmpty();
        assertThat(consulta.consultarPorId("OUTRA-EMPRESA", "USAGE-1")).isEmpty();
    }

    @Test
    void consultaEmpresaEmPeriodoComFimExclusivoOrdenacaoEPaginacao() {
        var repository = new RegistroConsumoIaRepositoryEmMemoria();
        var gravacao = new RegistrarConsumoIaService(repository);
        var consulta = new ConsultarConsumoIaService(repository);

        gravacao.registrar(comando("USAGE-2", "EMPRESA-1", INSTANTE_BASE.plusDays(2)));
        gravacao.registrar(comando("USAGE-1", "EMPRESA-1", INSTANTE_BASE));
        gravacao.registrar(comando("USAGE-3", "EMPRESA-1", INSTANTE_BASE.plusDays(31)));
        gravacao.registrar(comando("USAGE-4", "EMPRESA-2", INSTANTE_BASE.plusDays(1)));

        var resultado = consulta.consultarPorEmpresaEPeriodo(
                " EMPRESA-1 ",
                INSTANTE_BASE,
                INSTANTE_BASE.plusDays(31),
                0,
                1
        );

        assertThat(resultado.itens()).extracting("id").containsExactly("USAGE-1");
        assertThat(resultado.pagina()).isZero();
        assertThat(resultado.tamanho()).isOne();
        assertThat(resultado.totalElementos()).isEqualTo(2);
        assertThat(resultado.totalPaginas()).isEqualTo(2);

        var segundaPagina = consulta.consultarPorEmpresaEPeriodo(
                "EMPRESA-1",
                INSTANTE_BASE,
                INSTANTE_BASE.plusDays(31),
                1,
                1
        );
        assertThat(segundaPagina.itens()).extracting("id").containsExactly("USAGE-2");
    }

    @Test
    void rejeitaEmpresaOuPeriodoInvalidoNaConsulta() {
        var consulta = new ConsultarConsumoIaService(new RegistroConsumoIaRepositoryEmMemoria());

        assertThatIllegalArgumentException()
                .isThrownBy(() -> consulta.consultarPorEmpresaEPeriodo(
                        " ", INSTANTE_BASE, INSTANTE_BASE.plusDays(1), 0, 20
                ))
                .withMessage("O identificador da empresa não pode ser vazio");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> consulta.consultarPorEmpresaEPeriodo(
                        "EMPRESA-1", INSTANTE_BASE, INSTANTE_BASE, 0, 20
                ))
                .withMessage("O início do período deve ser anterior ao fim");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> consulta.consultarPorEmpresaEPeriodo(
                        "EMPRESA-1", INSTANTE_BASE, INSTANTE_BASE.plusDays(31).plusNanos(1), 0, 20
                ))
                .withMessage("O período consultado não pode ultrapassar 31 dias");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> consulta.consultarPorEmpresaEPeriodo(
                        "EMPRESA-1", INSTANTE_BASE, INSTANTE_BASE.plusDays(1), -1, 20
                ))
                .withMessage("O número da página não pode ser negativo");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> consulta.consultarPorEmpresaEPeriodo(
                        "EMPRESA-1", INSTANTE_BASE, INSTANTE_BASE.plusDays(1), 0, 101
                ))
                .withMessage("O tamanho da página deve estar entre 1 e 100");
    }

    @Test
    void rejeitaIdentificadoresInvalidosNaConsultaPorFuncionario() {
        var consulta = new ConsultarConsumoIaService(new RegistroConsumoIaRepositoryEmMemoria());
        for (String departamento : new String[]{null, " ", "x".repeat(65)}) {
            assertThatThrownBy(() -> consulta.consultarPorFuncionarioEDepartamento(
                    "EMPRESA-1", departamento, "FUNCIONARIO-1", INSTANTE_BASE,
                    INSTANTE_BASE.plusDays(1), 0, 20
            )).isInstanceOf(ConsultaConsumoIaInvalidaException.class);
        }
        for (String funcionario : new String[]{null, " ", "x".repeat(65)}) {
            assertThatThrownBy(() -> consulta.consultarPorFuncionarioEDepartamento(
                    "EMPRESA-1", "DEPARTAMENTO-1", funcionario, INSTANTE_BASE,
                    INSTANTE_BASE.plusDays(1), 0, 20
            )).isInstanceOf(ConsultaConsumoIaInvalidaException.class);
        }
    }

    @Test
    void rejeitaMetadadosInconsistentesDePagina() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new PaginaConsumoIa(List.of(), -1, 20, 0, 0))
                .withMessage("O número da página não pode ser negativo");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> new PaginaConsumoIa(List.of(), 0, 0, 0, 0))
                .withMessage("O tamanho da página deve ser positivo");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> new PaginaRegistroConsumoIa(List.of(), 0, 20, 21, 1))
                .withMessage("O total de páginas é incompatível com os demais metadados");
    }

    private static RegistrarConsumoIaCommand comando(
            String id,
            String empresaId,
            LocalDateTime ocorridoEm
    ) {
        return new RegistrarConsumoIaCommand(
                id,
                ocorridoEm,
                " COLABORADOR-1 ",
                empresaId,
                " DEPARTAMENTO-1 ",
                " FERRAMENTA-1 ",
                " MODELO-1 ",
                " Extensão VSCode ",
                18,
                1_526L,
                3_433L,
                BigDecimal.valueOf(261),
                "success",
                " ",
                " CC-01 "
        );
    }

    private static RegistrarConsumoIaCommand copiarComMetricas(
            RegistrarConsumoIaCommand base,
            Integer quantidadeRequisicoes,
            Long tokensEntrada,
            Long tokensSaida,
            BigDecimal latenciaMs
    ) {
        return new RegistrarConsumoIaCommand(
                base.id(),
                base.ocorridoEm(),
                base.colaboradorId(),
                base.empresaId(),
                base.departamentoId(),
                base.ferramentaId(),
                base.modeloId(),
                base.aplicacao(),
                quantidadeRequisicoes,
                tokensEntrada,
                tokensSaida,
                latenciaMs,
                base.status(),
                base.projetoId(),
                base.centroCusto()
        );
    }

    private static RegistrarConsumoIaCommand copiarComStatus(
            RegistrarConsumoIaCommand base,
            String status
    ) {
        return new RegistrarConsumoIaCommand(
                base.id(),
                base.ocorridoEm(),
                base.colaboradorId(),
                base.empresaId(),
                base.departamentoId(),
                base.ferramentaId(),
                base.modeloId(),
                base.aplicacao(),
                base.quantidadeRequisicoes(),
                base.tokensEntrada(),
                base.tokensSaida(),
                base.latenciaMs(),
                status,
                base.projetoId(),
                base.centroCusto()
        );
    }

    private static final class RegistroConsumoIaRepositoryEmMemoria
            implements RegistroConsumoIaRepository {

        private final Map<RegistroConsumoIaId, RegistroConsumoIa> registros = new LinkedHashMap<>();
        private RuntimeException falha;

        @Override
        public RegistroConsumoIa salvar(RegistroConsumoIa registro) {
            if (falha != null) {
                throw falha;
            }
            if (registros.putIfAbsent(registro.id(), registro) != null) {
                throw new ConsumoIaDuplicadoException(registro.id().valor());
            }
            return registro;
        }

        @Override
        public Optional<RegistroConsumoIa> buscarPorIdEEmpresa(
                RegistroConsumoIaId registroId,
                String empresaId
        ) {
            return Optional.ofNullable(registros.get(registroId))
                    .filter(registro -> registro.empresaId().equals(empresaId));
        }

        @Override
        public PaginaRegistroConsumoIa buscarPorEmpresaEPeriodo(
                String empresaId,
                LocalDateTime inicioInclusivo,
                LocalDateTime fimExclusivo,
                int pagina,
                int tamanho
        ) {
            var encontrados = registros.values().stream()
                    .filter(registro -> registro.empresaId().equals(empresaId))
                    .filter(registro -> !registro.ocorridoEm().isBefore(inicioInclusivo))
                    .filter(registro -> registro.ocorridoEm().isBefore(fimExclusivo))
                    .sorted(Comparator.comparing(RegistroConsumoIa::ocorridoEm)
                            .thenComparing(registro -> registro.id().valor()))
                    .toList();

            var inicioPagina = Math.min((long) pagina * tamanho, encontrados.size());
            var fimPagina = Math.min(inicioPagina + tamanho, encontrados.size());
            var itens = encontrados.subList((int) inicioPagina, (int) fimPagina);
            var totalPaginas = encontrados.isEmpty()
                    ? 0
                    : (int) Math.ceil((double) encontrados.size() / tamanho);

            return new PaginaRegistroConsumoIa(
                    itens,
                    pagina,
                    tamanho,
                    encontrados.size(),
                    totalPaginas
            );
        }

        @Override
        public PaginaRegistroConsumoIa buscarPorFuncionarioEDepartamento(
                String empresaId,
                String departamentoId,
                String funcionarioId,
                LocalDateTime inicioInclusivo,
                LocalDateTime fimExclusivo,
                int pagina,
                int tamanho
        ) {
            var encontrados = registros.values().stream()
                    .filter(registro -> registro.empresaId().equals(empresaId))
                    .filter(registro -> registro.departamentoId().equals(departamentoId))
                    .filter(registro -> registro.colaboradorId().equals(funcionarioId))
                    .filter(registro -> !registro.ocorridoEm().isBefore(inicioInclusivo))
                    .filter(registro -> registro.ocorridoEm().isBefore(fimExclusivo))
                    .sorted(Comparator.comparing(RegistroConsumoIa::ocorridoEm)
                            .thenComparing(registro -> registro.id().valor()))
                    .toList();
            var inicioPagina = Math.min((long) pagina * tamanho, encontrados.size());
            var fimPagina = Math.min(inicioPagina + tamanho, encontrados.size());
            return new PaginaRegistroConsumoIa(
                    encontrados.subList((int) inicioPagina, (int) fimPagina), pagina, tamanho,
                    encontrados.size(), encontrados.isEmpty()
                    ? 0 : (int) Math.ceil((double) encontrados.size() / tamanho)
            );
        }
    }
}
