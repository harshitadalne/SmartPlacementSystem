FROM eclipse-temurin:21-jdk-alpine
WORKDIR /app
COPY . .
RUN mkdir -p out && javac -d out -cp "lib/mysql-connector-j-26.10.0.jar" src/*.java src/dao/*.java src/model/*.java src/util/*.java
CMD ["java", "-cp", "out:lib/mysql-connector-j-26.10.0.jar", "AppServer"]