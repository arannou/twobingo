# Twobingo

Twobingo is a app (backend and frontend) for a bingo-style grid application that manages grids, users, cells, and participation relationships.

## Getting Started

### With Docker

The quickest way to run the whole application (PostgreSQL, backend and frontend):
```bash
cp .env.example .env        # then set POSTGRES_PASSWORD
docker compose up --build
```
Open `http://localhost`. See [docs/technical/deployment.md](docs/technical/deployment.md) for the variables.

### Without Docker

### Prerequisites
- Java 25 or higher
- Maven 3.6+
- PostgreSQL
### Build the Project
```bash
mvn clean install
```
### Run the Application
```bash
mvn spring-boot:run
```
This uses the `dev` profile: SQL logs, H2 console, stack traces.

Or run the packaged JAR, without the development settings:
```bash
java -jar target/twobingo-1.0.0.jar
```
The backend runs by default on `http://localhost:8081`.

## Database Configuration

### PostgreSQL (Default)
The application is configured in `src/main/resources/application.properties` to use PostgreSQL:
```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/twobingo
spring.datasource.username=postgres
spring.datasource.password=1234
spring.datasource.driver-class-name=org.postgresql.Driver
spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect
spring.jpa.hibernate.ddl-auto=validate
```
Create the database before running the app:
```sql
CREATE DATABASE twobingo;
```
### Optional H2 for Local Testing
To use H2 instead, uncomment or replace the datasource settings in `application.properties`:
```properties
spring.datasource.url=jdbc:h2:mem:testdb
spring.datasource.driverClassName=org.h2.Driver
spring.datasource.username=sa
spring.datasource.password=
spring.jpa.database-platform=org.hibernate.dialect.H2Dialect
```

## Tests

Run unit tests with:
```bash
mvn test
```

The linters and the tests also run on each pull request: see [testing-strategy.md](docs/technical/testing-strategy.md).

## Build for Production

```bash
mvn clean package -DskipTests
```
This produces an executable JAR in the `target/` folder.

## Notes

- The backend uses standard Spring Boot layers: controller → service → repository.
- User and grid relationships are managed through `Participation` entities.
- The README focuses on backend usage; frontend files are located in the `frontend/` directory.
1. **Hot Reload**: Press `Ctrl+Shift+F9` in IntelliJ or use DevTools to reload the application
2. **Database Initialization**: Liquibase creates and updates the tables at startup
3. **Logging**: Adjust logging levels in `application.properties` for debugging

## Technologies Used

- **Spring Boot 3.5.13**
- **Spring Data JPA**
- **Hibernate**
- **PostgreSQL** (Default database)
- **H2 Database** (Optional for testing)
- **Spring Web**
- **Maven**

## Important Documentation

- Architecture: ARCHITECTURE.md
- Requirements: docs/product/requirements.md
- Agent instructions: AGENTS.md

## License

This project is open-source and available under the MIT License.

## Support

For issues or questions, please create an issue in the repository.
