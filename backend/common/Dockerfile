FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY common/pom.xml common/pom.xml
COPY service/pom.xml service/pom.xml
COPY worker/pom.xml worker/pom.xml
RUN mvn -q -B -pl common -am dependency:go-offline
COPY common/src common/src
RUN mvn -q -B -pl common -am -DskipTests package
