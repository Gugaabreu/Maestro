package espm.qsoftaigovernance.organizacao.application;

import java.time.LocalDate;
import java.util.Optional;
import java.util.List;

/** Casos de uso administrativos da estrutura multiempresa. */
public interface EstruturaOrganizacionalUseCase {

    Empresa cadastrarEmpresa(EmpresaEntrada entrada);

    Empresa atualizarEmpresa(String empresaId, EmpresaAlteracao alteracao);

    Optional<Empresa> consultarEmpresa(String empresaId);

    List<Empresa> listarEmpresas();

    void excluirEmpresa(String empresaId);

    Departamento cadastrarDepartamento(String empresaId, DepartamentoEntrada entrada);

    Departamento atualizarDepartamento(String empresaId, String departamentoId, NomeAlteracao alteracao);

    Optional<Departamento> consultarDepartamento(String empresaId, String departamentoId);

    Cargo cadastrarCargo(String empresaId, CargoEntrada entrada);

    Cargo atualizarCargo(String empresaId, String cargoId, NomeAlteracao alteracao);

    Optional<Cargo> consultarCargo(String empresaId, String cargoId);

    Colaborador cadastrarColaborador(String empresaId, ColaboradorEntrada entrada);

    Colaborador atualizarColaborador(String empresaId, String colaboradorId, ColaboradorAlteracao alteracao);

    Optional<Colaborador> consultarColaborador(String empresaId, String colaboradorId);

    record EmpresaEntrada(
            String id,
            String nome,
            String setor,
            String porte,
            Integer quantidadeColaboradores
    ) {
    }

    record EmpresaAlteracao(
            String nome,
            String setor,
            String porte,
            Integer quantidadeColaboradores
    ) {
    }

    record Empresa(String id, String nome, String setor, String porte, int quantidadeColaboradores) {
    }

    record DepartamentoEntrada(String id, String nome) {
    }

    record CargoEntrada(String id, String nome) {
    }

    record NomeAlteracao(String nome) {
    }

    record Departamento(String id, String nome, Empresa empresa) {
    }

    record Cargo(String id, String nome, Empresa empresa) {
    }

    record ColaboradorEntrada(
            String id,
            String departamentoId,
            String cargoId,
            String senioridade,
            LocalDate dataContratacao,
            String centroCusto,
            boolean ativo
    ) {
    }

    record ColaboradorAlteracao(
            String departamentoId,
            String cargoId,
            String senioridade,
            LocalDate dataContratacao,
            String centroCusto,
            boolean ativo
    ) {
    }

    record Colaborador(
            String id,
            Empresa empresa,
            Departamento departamento,
            Cargo cargo,
            String senioridade,
            LocalDate dataContratacao,
            String centroCusto,
            boolean ativo
    ) {
    }
}
