FROM eclipse-temurin:17-jre-alpine
ARG MODULE
COPY ${MODULE}/target/${MODULE}-*.jar /app.jar
USER 10001
ENTRYPOINT ["java","-jar","/app.jar"]
