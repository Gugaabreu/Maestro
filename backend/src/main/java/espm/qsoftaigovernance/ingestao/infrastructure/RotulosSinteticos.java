package espm.qsoftaigovernance.ingestao.infrastructure;

import java.util.Map;

/** Corrige apenas rótulos de apresentação conhecidos da carga sintética. */
final class RotulosSinteticos {
    private static final Map<String, String> CORRECOES = Map.ofEntries(
            Map.entry("NexoCode Solucoes", "NexoCode Soluções"),
            Map.entry("Vortice Software", "Vórtice Software"),
            Map.entry("Fincredi Solucoes Financeiras", "Fincredi Soluções Financeiras"),
            Map.entry("Metalurgica Vale Forte", "Metalúrgica Vale Forte"),
            Map.entry("Quimica Bandeirantes", "Química Bandeirantes"),
            Map.entry("TextilNorte Manufatura", "TêxtilNorte Manufatura"),
            Map.entry("Industria", "Indústria"),
            Map.entry("Servicos", "Serviços"),
            Map.entry("Media", "Média"),
            Map.entry("JURIDICO", "JURÍDICO"),
            Map.entry("OPERACOES BANCARIAS", "OPERAÇÕES BANCÁRIAS"),
            Map.entry("TECNOLOGIA DA INFORMACAO", "TECNOLOGIA DA INFORMAÇÃO"),
            Map.entry("PRODUCAO", "PRODUÇÃO"),
            Map.entry("MANUTENCAO", "MANUTENÇÃO"),
            Map.entry("LOGISTICA", "LOGÍSTICA"),
            Map.entry("OPERACOES", "OPERAÇÕES"),
            Map.entry("CRIACAO", "CRIAÇÃO"),
            Map.entry("MIDIA E PERFORMANCE", "MÍDIA E PERFORMANCE"),
            Map.entry("PLANEJAMENTO E ESTRATEGIA", "PLANEJAMENTO E ESTRATÉGIA"),
            Map.entry("OPERACOES DE LOJA", "OPERAÇÕES DE LOJA"),
            Map.entry("LOGISTICA E SUPPLY CHAIN", "LOGÍSTICA E SUPPLY CHAIN"),
            Map.entry("Analista Juridico", "Analista Jurídico"),
            Map.entry("Analista de Logistica", "Analista de Logística"),
            Map.entry("Analista de Midia Paga", "Analista de Mídia Paga"),
            Map.entry("Analista de Operacoes", "Analista de Operações"),
            Map.entry("Comprador(a) Tecnico(a)", "Comprador(a) Técnico(a)"),
            Map.entry("Controller Junior", "Controller Júnior"),
            Map.entry("Coordenador(a) de Logistica", "Coordenador(a) de Logística"),
            Map.entry("Coordenador(a) de Operacoes", "Coordenador(a) de Operações"),
            Map.entry("Designer Grafico", "Designer Gráfico"),
            Map.entry("Engenheiro(a) de Manutencao", "Engenheiro(a) de Manutenção"),
            Map.entry("Especialista em Midias Digitais", "Especialista em Mídias Digitais"),
            Map.entry("Especialista em Produtos Bancarios", "Especialista em Produtos Bancários"),
            Map.entry("Operador(a) de Producao", "Operador(a) de Produção"),
            Map.entry("Planejador(a) Estrategico(a)", "Planejador(a) Estratégico(a)"),
            Map.entry("Redator(a) Publicitario(a)", "Redator(a) Publicitário(a)"),
            Map.entry("Supervisor(a) de Producao", "Supervisor(a) de Produção"),
            Map.entry("Suporte Tecnico", "Suporte Técnico"),
            Map.entry("Tecnico(a) de Manutencao", "Técnico(a) de Manutenção"),
            Map.entry("Tecnico(a) de Producao", "Técnico(a) de Produção"),
            Map.entry("Junior", "Júnior"),
            Map.entry("Senior", "Sênior")
    );

    private RotulosSinteticos() { }

    static String corrigir(String rotulo) {
        return CORRECOES.getOrDefault(rotulo, rotulo);
    }
}
