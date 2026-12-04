FROM eclipse-temurin:8-jdk
WORKDIR /app
COPY backend/src/ ./src/
RUN mkdir -p out && javac -d out $(find src -type f -name "*.java")
EXPOSE 8080
CMD ["java", "-cp", "out", "app.scheduler.Main"]
