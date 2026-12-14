# syntax=docker/dockerfile:1
#
# Imagem da API em dois estágios (multi-stage):
#  1. "build": JDK 21 completo + Maven, compila e empacota o jar e monta, com jlink,
#     um JRE 21 só com os módulos do Java que a aplicação usa;
#  2. imagem final: Alpine + esse JRE enxuto + a aplicação. O JDK, o Maven, o código-fonte
#     e o cache de dependências ficam no estágio 1 e não vão para a imagem final.
#
# O build usa a variante Alpine do JDK porque o JRE gerado pelo jlink precisa ser da mesma
# família de sistema da imagem final (Alpine usa a biblioteca C musl, não a glibc).

# ---------- estágio 1: build ----------
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /build

# Primeiro só o que define as dependências: enquanto o pom.xml não mudar, o Docker
# reaproveita esta camada e não baixa tudo de novo.
COPY mvnw pom.xml ./
COPY .mvn/ .mvn/
# garante fim de linha Unix no mvnw, mesmo se o checkout no Windows trouxe CRLF
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw
# --mount=type=cache: o repositório local do Maven (~/.m2) persiste entre builds
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q dependency:go-offline

COPY src/ src/
# Os testes NÃO rodam aqui: os de integração precisam de Docker (Testcontainers), que não
# existe dentro do build. Eles rodam no ./mvnw verify do scripts/verificar.sh e da CI.
# Depois do package, o "extract --layers" separa o jar em camadas (dependências mudam pouco,
# o código muda sempre).
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q -DskipTests package \
    && cp target/fintrack-*.jar application.jar \
    && java -Djarmode=tools -jar application.jar extract --layers --destination extraido

# JRE sob medida: o jdeps lista os módulos que o código e as bibliotecas usam, e o jlink
# monta um runtime só com eles. Os módulos da lista fixa são carregados por reflexão ou por
# serviço (o jdeps não os enxerga): jdk.crypto.ec (TLS), jdk.management (métricas da JVM no
# Actuator), jdk.zipfs (leitura de jars), jdk.localedata (formatos em pt-BR).
RUN mkdir /tmp/classpath \
    && find extraido -path '*/lib/*.jar' -exec cp {} /tmp/classpath/ \; \
    && jdeps --ignore-missing-deps -q --recursive --multi-release 21 --print-module-deps \
          --class-path '/tmp/classpath/*' extraido/application/application.jar > modulos.txt \
    && echo "módulos detectados: $(cat modulos.txt)" \
    && jlink --add-modules "$(cat modulos.txt),jdk.crypto.ec,jdk.management,jdk.zipfs,jdk.localedata" \
             --include-locales=en,pt-BR \
             --strip-debug --no-man-pages --no-header-files --compress=zip-6 \
             --output /jre

# ---------- estágio 2: execução ----------
FROM alpine:3.22

ENV JAVA_HOME=/opt/java
ENV PATH="${JAVA_HOME}/bin:${PATH}"
COPY --from=build /jre ${JAVA_HOME}

# usuário sem privilégios: se alguém explorar uma falha na aplicação, não vira root no container
RUN addgroup -S fintrack && adduser -S -G fintrack fintrack
WORKDIR /app

# uma camada por grupo, da que menos muda para a que mais muda: num rebuild depois de
# alterar só o código, as camadas de dependências vêm do cache e o push/pull é pequeno
COPY --from=build /build/extraido/dependencies/ ./
COPY --from=build /build/extraido/spring-boot-loader/ ./
COPY --from=build /build/extraido/snapshot-dependencies/ ./
COPY --from=build /build/extraido/application/ ./

USER fintrack
EXPOSE 8081

# o Docker consulta o health do Actuator; "unhealthy" depois de 3 falhas seguidas.
# start-period: tempo de subida (Flyway + Hibernate) em que falhas não contam.
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=3 \
    CMD wget -qO- http://localhost:8081/actuator/health > /dev/null || exit 1

# CMD (e não ENTRYPOINT) para "docker run <imagem> id" executar o id no lugar da aplicação.
# Forma de lista (exec): o java é o processo 1 e recebe o SIGTERM do docker stop direto,
# o que permite o graceful shutdown. MaxRAMPercentage: heap proporcional ao limite do container.
CMD ["java", "-XX:MaxRAMPercentage=75", "-jar", "application.jar"]
