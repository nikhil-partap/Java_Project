FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /app
COPY backend/src ./src
COPY backend/lib ./lib
RUN javac -encoding UTF-8 -d out -sourcepath src src/com/campusmarketplace/Main.java

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /app/out ./out
COPY --from=build /app/lib ./lib
EXPOSE 8080
CMD ["java", "-cp", "out:lib/mysql-connector-j-26.10.0.jar", "com.campusmarketplace.Main"]
