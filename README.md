# Zygo Backend (Spring Modulith + Java 21 + PostGIS + Redis)

## Quick Start
1. Copy `.env.example` to `.env` (or use defaults in `application-dev.yml`).
2. Start PostgreSQL + PostGIS and Redis:
   ```bash
   docker compose -f docker/docker-compose.yml up -d
   ```
3. Run the backend:
   ```bash
   mvn spring-boot:run
   ```
4. Open Swagger UI: `http://localhost:8080/swagger-ui.html`
5. Verify Spring Modulith boundaries:
   ```bash
   mvn test
   ```
