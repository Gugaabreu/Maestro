package espm.qsoftaigovernance.aprendizado.application.spi;

import espm.qsoftaigovernance.aprendizado.domain.Oferta;
import espm.qsoftaigovernance.aprendizado.domain.Rubrica;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface AprendizadoRepository {
    record Pessoa(String empresaId, String funcionarioId) { }
    record Licao(
            UUID id, UUID tecnicaId, String codigo, String titulo, int duracao, String teoria, String conceito,
            String pratica, String desafio, String origem, Rubrica rubrica
    ) { }
    record Publicacao(Oferta oferta, Licao licao) { }
    record Condicao(String indicador, String operador, BigDecimal limiar) { }
    record Regra(UUID id, UUID tecnicaId, String tipo, boolean ativa, int precedencia, Integer janelaDias,
                 List<Condicao> condicoes) { }
    record Tentativa(int numero, String chave, boolean aprovada, List<String> atendidos,
                     List<String> naoAtendidos, Instant avaliadaEm) { }

    List<Licao> catalogo(String papel);
    Optional<String> politica(UUID tecnicaId, String empresaId);
    List<Regra> regras(String empresaId);
    Optional<Regra> regraDaOferta(UUID regraId);
    List<Publicacao> ofertas(Pessoa pessoa);
    Optional<Publicacao> buscar(Pessoa pessoa, UUID id);
    void bloquearLicao(UUID tecnicaId);
    boolean bloquearOferta(Pessoa pessoa, UUID id);
    void inserir(Pessoa pessoa, Oferta oferta);
    void atualizarEstado(Pessoa pessoa, UUID ofertaId, Oferta.Estado estado);
    List<Oferta.Passo> passos(UUID ofertaId);
    Instant ultimaInteracao(Oferta oferta);
    List<Tentativa> tentativas(UUID ofertaId);
    void registrarPasso(UUID ofertaId, Oferta.Passo passo, Instant instante);
    void registrarTentativa(UUID ofertaId, Tentativa tentativa);
    void registrarUtilidade(UUID ofertaId, int nota, Instant instante);
    void registrarSnapshot(UUID ofertaId, Map<String, BigDecimal> valores);
}
