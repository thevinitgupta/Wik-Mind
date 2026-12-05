# ADR-008: Service owns database schema

Accepted.

The service runs Flyway and is the schema authority. The worker uses JDBC/JdbcClient with Flyway
disabled, so migration ordering is explicit and worker instances never compete to evolve shared
tables.
