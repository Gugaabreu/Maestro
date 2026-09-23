package espm.qsoftaigovernance.gatewayia.application;

@FunctionalInterface
public interface AutorizadorModeloIa {
    void exigirAutorizado(
            String empresaId, String ferramentaId, String modeloId, String provedor, String modelo);
}
