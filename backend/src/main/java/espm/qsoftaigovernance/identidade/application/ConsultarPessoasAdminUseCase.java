package espm.qsoftaigovernance.identidade.application;

import java.time.LocalDate;
import java.util.List;

public interface ConsultarPessoasAdminUseCase {

    Pagina listar(Filtro filtro);

    Catalogos catalogos();

    record Filtro(
            String nome,
            List<String> empresas,
            List<PapelAcesso> perfis,
            List<String> departamentos,
            List<String> cargos,
            Boolean ativo,
            int pagina,
            int tamanho,
            String ordenarPor,
            boolean crescente
    ) {
        public Filtro(String nome, List<PapelAcesso> perfis, List<String> departamentos, List<String> cargos,
                      Boolean ativo, int pagina, int tamanho, String ordenarPor, boolean crescente) {
            this(nome, List.of(), perfis, departamentos, cargos, ativo, pagina, tamanho, ordenarPor, crescente);
        }
    }

    record PessoaResumo(
            String id,
            String empresaId,
            String empresaNome,
            String nomeCompleto,
            String email,
            PapelAcesso perfil,
            String departamentoId,
            String departamentoNome,
            String cargoId,
            String cargoNome,
            String senioridade,
            LocalDate dataContratacao,
            String centroCusto,
            boolean ativo
    ) {
    }

    record Pagina(List<PessoaResumo> itens, long total, int pagina, int tamanho, int totalPaginas) {
    }

    record Opcao(String id, String nome, String empresaId) {
    }

    record Catalogos(List<Opcao> empresas, List<Opcao> departamentos, List<Opcao> cargos) {
    }
}

