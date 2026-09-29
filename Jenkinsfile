pipeline {
    agent any

    options {
        timestamps()
    }

    stages {
        stage('Testes Backend') {
            steps {
                dir('backend') {
                    bat 'mvnw.cmd -B test'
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
        }
    }
}