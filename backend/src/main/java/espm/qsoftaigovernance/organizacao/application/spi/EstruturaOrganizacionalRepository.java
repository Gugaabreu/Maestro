package espm.qsoftaigovernance.organizacao.application.spi;

import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Cargo;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Colaborador;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Departamento;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Empresa;

import java.time.LocalDate;
import java.util.Optional;
import java.util.List;

public interface EstruturaOrganizacionalRepository {

    Empresa criarEmpresa(String id, String nome, String setor, String porte, int quantidadeColaboradores);

    Empresa atualizarEmpresa(String id, String nome, String setor, String porte, int quantidadeColaboradores);

    Optional<Empresa> consultarEmpresa(String id);

    List<Empresa> listarEmpresas();

    void excluirEmpresa(String id);

    Departamento criarDepartamento(String empresaId, String id, String nome);

    Departamento atualizarDepartamento(String empresaId, String id, String nome);

    Optional<Departamento> consultarDepartamento(String empresaId, String id);

    Cargo criarCargo(String empresaId, String id, String nome);

    Cargo atualizarCargo(String empresaId, String id, String nome);

    Optional<Cargo> consultarCargo(String empresaId, String id);

    Colaborador criarColaborador(
            String empresaId,
            String id,
            String departamentoId,
            String cargoId,
            String senioridade,
            LocalDate dataContratacao,
            String centroCusto,
            boolean ativo
    );

    Colaborador atualizarColaborador(
            String empresaId,
            String id,
            String departamentoId,
            String cargoId,
            String senioridade,
            LocalDate dataContratacao,
            String centroCusto,
            boolean ativo
    );

    Optional<Colaborador> consultarColaborador(String empresaId, String id);
}
