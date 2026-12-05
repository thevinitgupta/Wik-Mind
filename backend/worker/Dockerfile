FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY common/pom.xml common/pom.xml
COPY service/pom.xml service/pom.xml
COPY worker/pom.xml worker/pom.xml
RUN mvn -q -B -pl worker -am dependency:go-offline
COPY common/src common/src
COPY worker/src worker/src
RUN mvn -q -B -pl worker -am -DskipTests package

FROM eclipse-temurin:21-jre AS layers
COPY --from=build /workspace/worker/target/wikmind-worker-*.jar application.jar
RUN java -Djarmode=tools -jar application.jar extract --layers --destination /layers

FROM eclipse-temurin:21-jre
RUN groupadd --system wikmind && useradd --system --gid wikmind --no-create-home wikmind
WORKDIR /app
COPY --from=layers /layers/dependencies/ ./
COPY --from=layers /layers/spring-boot-loader/ ./
COPY --from=layers /layers/snapshot-dependencies/ ./
COPY --from=layers /layers/application/ ./
USER wikmind
EXPOSE 8081
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=5 CMD \
  bash -c 'exec 3<>/dev/tcp/127.0.0.1/8081 && printf "GET /actuator/health/readiness HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n" >&3 && grep -q "200" <&3'
ENTRYPOINT ["java","org.springframework.boot.loader.launch.JarLauncher"]
