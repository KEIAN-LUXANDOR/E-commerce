FROM eclipse-temurin:25-jre

WORKDIR /app

COPY target/backend-0.0.1-SNAPSHOT.jar app.jar

USER 10001:10001

EXPOSE 8080

ENTRYPOINT ["java", "-Xms128m", "-Xmx384m", "-XX:MaxMetaspaceSize=160m", "-XX:+UseSerialGC", "-jar", "/app/app.jar"]