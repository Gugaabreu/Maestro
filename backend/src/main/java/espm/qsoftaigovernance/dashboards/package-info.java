/**
 * Consultas por perfil, projeções, relatórios e recomendações.
 */
@org.springframework.modulith.ApplicationModule(
        displayName = "Dashboards e Relatórios",
        allowedDependencies = {"metricas::api", "governanca::api", "creditos::api", "identidade::api", "aprendizado::api"}
)
package espm.qsoftaigovernance.dashboards;
