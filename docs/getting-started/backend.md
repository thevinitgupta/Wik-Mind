# Backend Setup

```bash
cd infrastructure/docker
docker compose up -d
```

```bash
cd backend
./mvnw -pl service spring-boot:run
```

Responsibilities:

- Flyway migrations
- Object storage initialization
- REST API startup

The service owns schema migrations and publishes processing events. Start the asynchronous worker in
another terminal:

```bash
./mvnw -pl worker spring-boot:run
```

Run unit tests and Docker-gated integration tests from `backend/`:

```bash
mvn -B test
mvn -B verify
```

Integration tests are skipped locally when Docker is unavailable.
