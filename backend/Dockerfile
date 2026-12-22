# ---------- Estágio 1: compila o projeto ----------
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

# Copia só o necessário para baixar as dependências (aproveita o cache do Docker)
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
# Garante finais de linha corretos (arquivos criados no Windows) e permissão de execução
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw \
    && ./mvnw -B dependency:go-offline

COPY src ./src
# Os testes rodam na pipeline de CI, e não na construção da imagem
RUN ./mvnw -B -DskipTests package

# ---------- Estágio 2: imagem final, só com o Java de execução ----------
FROM eclipse-temurin:21-jre
WORKDIR /app

# Usuário sem privilégios: a API não roda como root
RUN groupadd --system nexamed && useradd --system --gid nexamed --no-create-home nexamed

COPY --from=build /app/target/*.jar app.jar

USER nexamed
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
