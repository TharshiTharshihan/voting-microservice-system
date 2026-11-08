# Stage 1: build the jar with the Maven wrapper.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

# Download dependencies first, so they're cached until pom.xml changes.
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -B -q dependency:go-offline

COPY src src
RUN ./mvnw -B -q package -DskipTests

# Stage 2: run the jar on a smaller Java runtime image.
FROM eclipse-temurin:21-jre
WORKDIR /app

# Run as a normal user instead of root.
RUN useradd --system --uid 1001 spring
USER spring

COPY --from=build /app/target/*.jar app.jar

# Use at most 75% of the container's memory, which matters on small free plans.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "app.jar"]
