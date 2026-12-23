FROM maven:3.9.9-eclipse-temurin-21
WORKDIR /tests
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
ENV API_BASE_URI=http://host.docker.internal:8080
CMD ["sh", "-c", "mvn -B test -Dapi.baseUri=\"$API_BASE_URI\""]