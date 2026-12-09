# Dockerfile for Spring Boot JVM (Classic) build
# Uses Java 25 on Distroless

FROM gcr.io/distroless/java25-debian13:nonroot@sha256:1824306a43ade0e23658a606e8b6bd4422778a5e5d437cfc7c4035dce32396ca

# Set the port environment variable (Spring Boot will pick this up)
ENV SERVER_PORT=80

# Copy the built JAR file
# Note: The context must include build/libs/ containing the jar
COPY build/libs/*.jar /app/app.jar

# Expose port 80
EXPOSE 80

# Run the jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
