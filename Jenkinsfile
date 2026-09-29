pipeline {
    agent any

    options {
        timestamps()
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

        recordCoverage(
            tools: [[
                parser: 'JACOCO',
                pattern: 'backend/target/site/jacoco/jacoco.xml'
            ]],
            id: 'jacoco',
            name: 'Cobertura JaCoCo',
            sourceCodeRetention: 'LAST_BUILD',
            enabledForFailure: true,
            failOnError: true
        )
    }
}
}