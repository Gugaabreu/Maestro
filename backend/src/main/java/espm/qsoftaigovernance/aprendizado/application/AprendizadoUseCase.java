package espm.qsoftaigovernance.aprendizado.application;

import java.util.List;
import java.util.UUID;

public interface AprendizadoUseCase {
    Painel consultar(String empresaId);
    Painel efetivarContexto(String empresaId, String usuarioAutenticado, String tela);
    Resumo pedir(String empresaId, String codigoTecnica);
    Detalhe detalhar(String empresaId, UUID ofertaId);
    void registrarPasso(String empresaId, UUID ofertaId, String passo);
    void dispensar(String empresaId, UUID ofertaId);
    Avaliacao avaliar(String empresaId, UUID ofertaId, String chave, String texto);
    void registrarUtilidade(String empresaId, UUID ofertaId, Integer nota);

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
