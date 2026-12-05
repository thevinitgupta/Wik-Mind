package com.wikmind.worker.processing;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class ConcurrentClaimIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("pgvector/pgvector:pg17");

    @Test
    void onlyOneConcurrentWorkerClaimsAJob() {
        var dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        var jdbc = JdbcClient.create(dataSource);
        jdbc.sql("""
                CREATE TABLE processing_jobs (
                    id uuid PRIMARY KEY, source_version_id uuid NOT NULL,
                    processing_status varchar(20) NOT NULL, attempt_count integer NOT NULL,
                    next_attempt_at timestamptz, locked_until timestamptz, worker_id varchar(100),
                    started_at timestamptz, updated_at timestamptz NOT NULL
                );
                CREATE TABLE source_versions (id uuid PRIMARY KEY, status varchar(20));
                """).update();
        UUID jobId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        jdbc.sql("INSERT INTO source_versions VALUES (?, 'UPLOADED')").param(versionId).update();
        jdbc.sql("""
                INSERT INTO processing_jobs(id, source_version_id, processing_status, attempt_count, updated_at)
                VALUES (?, ?, 'QUEUED', 0, now())
                """).param(jobId).param(versionId).update();

        var repository = new ProcessingJobLifecycleRepository(jdbc);
        var first = CompletableFuture.supplyAsync(
                () -> repository.claim(jobId, 0, "worker-a", Duration.ofMinutes(1)));
        var second = CompletableFuture.supplyAsync(
                () -> repository.claim(jobId, 0, "worker-b", Duration.ofMinutes(1)));

        assertThat(first.join() ^ second.join()).isTrue();
        assertThat(jdbc.sql("SELECT worker_id FROM processing_jobs WHERE id = ?")
                .param(jobId).query(String.class).single()).isIn("worker-a", "worker-b");
    }
}
