# Redtrace in one image: the React pages are built, put into the Spring Boot jar, and run on a small JRE.
# Build: docker build -t redtrace .   Run: see docker-compose.yml. Tests run in CI, not here.

FROM node:24-alpine AS pages
WORKDIR /src/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM eclipse-temurin:25-jdk AS jar
WORKDIR /src
COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY github-client github-client
COPY harvester harvester
COPY analyzer analyzer
COPY backend backend
COPY --from=pages /src/frontend/dist frontend/dist
RUN chmod +x mvnw && ./mvnw -B -q -pl backend -am package -DskipTests

FROM eclipse-temurin:25-jre
RUN useradd --system --uid 10001 --no-create-home redtrace
COPY --from=jar /src/backend/target/redtrace-backend-0.0.1-SNAPSHOT.jar /app/redtrace.jar
USER 10001
EXPOSE 8080
# Small free hosts give about 512 MB: keep the heap well below that.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k"
ENTRYPOINT ["java", "-jar", "/app/redtrace.jar"]
