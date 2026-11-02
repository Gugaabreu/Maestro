pipeline {
    agent any

    options {
        timestamps()
        disableConcurrentBuilds()
    }

    stages {
        stage('Testes e cobertura Backend') {
            steps {
                dir('backend') {
                    bat 'mvnw.cmd -B clean verify'
                }
            }
        }

        stage('Testes Frontend') {
            steps {
                dir('frontend') {
                    bat 'npm ci'
                    bat 'npm test'
                    bat 'npm run build'
                }
            }
        }
    }

    post {
        always {
            junit(
                testResults: 'backend/target/surefire-reports/*.xml',
                allowEmptyResults: true
            )

            script {
                if (fileExists('backend/target/site/jacoco/jacoco.xml')) {
                    discoverReferenceBuild(referenceJob: 'Projeto Integrado IV - Maestro/main')

                    recordCoverage(
                        tools: [[
                            parser: 'JACOCO',
                            pattern: 'backend/target/site/jacoco/jacoco.xml'
                        ]],
                        id: 'jacoco',
                        name: 'Cobertura JaCoCo',
                        sourceDirectories: [[
                            path: 'backend/src/main/java'
                        ]],
                        sourceCodeRetention: 'LAST_BUILD',
                        skipPublishingChecks: true,
                        enabledForFailure: true,
                        failOnError: true,
                        qualityGates: [
                            [
                                metric: 'LINE',
                                baseline: 'PROJECT',
                                threshold: 86.0,
                                criticality: 'FAILURE'
                            ],
                            [
                                metric: 'BRANCH',
                                baseline: 'PROJECT',
                                threshold: 90.0,
                                criticality: 'FAILURE'
                            ],
                            [
                                metric: 'LINE',
                                baseline: 'PROJECT_DELTA',
                                threshold: 0.0,
                                criticality: 'FAILURE'
                            ],
                            [
                                metric: 'BRANCH',
                                baseline: 'PROJECT_DELTA',
                                threshold: 0.0,
                                criticality: 'FAILURE'
                            ]
                        ]
                    )

                    publishHTML(target: [
                        reportDir: 'backend/target/site/jacoco',
                        reportFiles: 'index.html',
                        reportName: 'JaCoCo — Relatório Completo',
                        reportTitles: 'Cobertura e Complexidade por Método',
                        keepAll: true,
                        alwaysLinkToLastBuild: true,
                        allowMissing: false
                    ])

                    archiveArtifacts(
                        artifacts: 'backend/target/site/jacoco/**/*',
                        fingerprint: true,
                        allowEmptyArchive: false
                    )
                } else {
                    error 'Relatório JaCoCo ausente: verifique a falha no estágio Backend.'
                }
            }
        }
    }
}
