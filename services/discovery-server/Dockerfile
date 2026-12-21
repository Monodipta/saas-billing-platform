FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY pom.xml .
COPY shared/pom.xml ./shared/pom.xml
COPY services/discovery-server ./services/discovery-server
COPY services/auth-service/pom.xml ./services/auth-service/pom.xml
COPY services/api-gateway/pom.xml ./services/api-gateway/pom.xml
COPY services/billing-service/pom.xml ./services/billing-service/pom.xml
COPY services/usage-aggregator/pom.xml ./services/usage-aggregator/pom.xml
COPY services/invoice-service/pom.xml ./services/invoice-service/pom.xml
COPY services/payment-service/pom.xml ./services/payment-service/pom.xml

RUN mvn -B -pl services/discovery-server -am clean package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S spring && adduser -S spring -G spring
USER spring:spring
COPY --from=build /workspace/services/discovery-server/target/*.jar app.jar
EXPOSE 8761
ENTRYPOINT ["java", "-Duser.timezone=UTC", "-jar", "app.jar"]
