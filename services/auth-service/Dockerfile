FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY pom.xml .
COPY shared ./shared
COPY services/auth-service ./services/auth-service

# Ensure reactor modules referenced by parent POM exist as empty placeholders for dependency resolution
COPY services/discovery-server/pom.xml ./services/discovery-server/pom.xml
COPY services/api-gateway/pom.xml ./services/api-gateway/pom.xml
COPY services/billing-service/pom.xml ./services/billing-service/pom.xml
COPY services/usage-aggregator/pom.xml ./services/usage-aggregator/pom.xml
COPY services/invoice-service/pom.xml ./services/invoice-service/pom.xml
COPY services/payment-service/pom.xml ./services/payment-service/pom.xml

RUN mvn -B -pl services/auth-service -am clean package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S spring && adduser -S spring -G spring
USER spring:spring
COPY --from=build /workspace/services/auth-service/target/*.jar app.jar
EXPOSE 8085
ENTRYPOINT ["java", "-Duser.timezone=UTC", "-jar", "app.jar"]
