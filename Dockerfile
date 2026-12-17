FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src src
RUN mvn -B clean package
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/quickhelp-1.0.jar /app/quickhelp.jar
USER 10001
ENV SERVER_ADDRESS=0.0.0.0 TZ=Asia/Kolkata
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/quickhelp.jar"]
