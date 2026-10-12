FROM eclipse-temurin:25-jdk-alpine@sha256:09349d79941fd53bb3d487b393ca118d8853c08c09193f416fe6a8718df9e732 AS build

WORKDIR /workspace
COPY .mvn .mvn
COPY mvnw pom.xml ./
# O checkout no Windows pode preservar CRLF; o shell Alpine requer LF no shebang.
RUN sed -i 's/\r$//' mvnw \
    && chmod +x mvnw \
    && ./mvnw -B -ntp dependency:go-offline

COPY src src
RUN ./mvnw -B -ntp -DskipTests package

FROM eclipse-temurin:25-jre-alpine@sha256:3137541deb3cac6626b5d9a4a2187bc0d6a34312f858bd2c67dd01e732e6b682

RUN apk add --no-cache curl \
    && addgroup -S qsoft \
    && adduser -S qsoft -G qsoft

WORKDIR /app
COPY --from=build --chown=qsoft:qsoft /workspace/target/qsoft-ai-governance.jar app.jar

USER qsoft
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
