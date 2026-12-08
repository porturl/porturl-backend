# Dockerfile for Spring Boot JVM (Classic) build
# Uses Java 25 on Distroless

FROM gcr.io/distroless/java25-debian13:nonroot@sha256:4618e7a1a1f5177222985347e1ffd503076f6be5837b89c8fd02800bd8551bde

# Set the port environment variable (Spring Boot will pick this up)
ENV SERVER_PORT=80

# Copy the built JAR file
# Note: The context must include build/libs/ containing the jar
COPY build/libs/*.jar /app/app.jar

# Expose port 80
EXPOSE 80

# Run the jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
