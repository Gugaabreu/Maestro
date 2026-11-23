package espm.qsoftaigovernance.aprendizado.application;

import espm.qsoftaigovernance.identidade.application.PapelAcesso;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface AprendizadoUseCase {
    Painel consultar(String empresaId, Tela tela);
    Painel efetivarContexto(String empresaId, String usuarioAutenticado, ContextoOferta contexto);
    Resumo pedir(String empresaId, String codigoTecnica);
    Detalhe detalhar(String empresaId, UUID ofertaId);
    void registrarPasso(String empresaId, UUID ofertaId, String passo);
    void dispensar(String empresaId, UUID ofertaId);
    Avaliacao avaliar(String empresaId, UUID ofertaId, String chave, String texto);
    void registrarUtilidade(String empresaId, UUID ofertaId, Integer nota);

    enum Tela {
        PAINEL_COLABORADOR(PapelAcesso.COLLABORATOR),
        PAINEL_GESTOR(PapelAcesso.MANAGER),
        PAINEL_ADMIN(PapelAcesso.TENANT_ADMIN);

        private final PapelAcesso perfil;

        Tela(PapelAcesso perfil) {
            this.perfil = perfil;
        }

        public PapelAcesso perfil() {
            return perfil;
        }
    }

    record ContextoOferta(Tela tela, LocalDate from, LocalDate to) {
        private static final Set<Long> JANELAS_DO_PAINEL = Set.of(1L, 2L, 3L, 6L);

        public ContextoOferta {
            if (tela == null || (tela == Tela.PAINEL_GESTOR ? !janelaValida(from, to) : from != null || to != null)) {
                throw new AprendizadoException(AprendizadoException.Tipo.INVALIDO);
            }
        }

        private static boolean janelaValida(LocalDate from, LocalDate to) {
            return from != null && to != null && from.getDayOfMonth() == 1 && to.getDayOfMonth() == 1
                    && JANELAS_DO_PAINEL.contains(ChronoUnit.MONTHS.between(from, to));
        }
    }

    record Painel(List<Resumo> ofertas, List<Tecnica> catalogo) { }
    record Tecnica(String codigoTecnica, String titulo) { }
    record Resumo(UUID ofertaId, String codigoTecnica, String titulo, String estado, int tentativasRestantes) { }
    record Detalhe(
            UUID ofertaId, String codigoTecnica, String titulo, String estado,
            String teoria, String conceito, String pratica, String enunciadoDesafio,
            List<String> passosVistos, int tentativasRestantes, int duracaoAlvoSegundos,
            String origem, String trechoPoliticaEmpresa
    ) { }
    record Avaliacao(
            String resultado, List<String> criteriosAtendidos, List<String> criteriosNaoAtendidos,
            List<String> feedback, int tentativasRestantes
    ) { }
}
