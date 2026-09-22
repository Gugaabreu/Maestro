package espm.qsoftaigovernance.identidade.application;

/** Papéis mínimos necessários ao ciclo de autenticação do MVP. */
public enum PapelAcesso {
    PLATFORM_ADMIN,
    TENANT_ADMIN,
    MANAGER,
    COLLABORATOR,
    /** @deprecated Compatibilidade temporária com dados e tokens emitidos antes da migração V18. */
    @Deprecated(forRemoval = true)
    TENANT_USER
}
