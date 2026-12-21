FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY pom.xml .
COPY shared ./shared
COPY services/discovery-server/pom.xml ./services/discovery-server/pom.xml
COPY services/auth-service/pom.xml ./services/auth-service/pom.xml
COPY services/api-gateway/pom.xml ./services/api-gateway/pom.xml
COPY services/billing-service/pom.xml ./services/billing-service/pom.xml
COPY services/usage-aggregator/pom.xml ./services/usage-aggregator/pom.xml
COPY services/invoice-service ./services/invoice-service
COPY services/payment-service/pom.xml ./services/payment-service/pom.xml

RUN mvn -B -pl services/invoice-service -am clean package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S spring && adduser -S spring -G spring
USER spring:spring
COPY --from=build /workspace/services/invoice-service/target/*.jar app.jar
EXPOSE 8082
ENTRYPOINT ["java", "-Duser.timezone=UTC", "-jar", "app.jar"]
