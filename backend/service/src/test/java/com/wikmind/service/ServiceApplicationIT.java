package com.wikmind.service;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@Disabled("Needs live Postgres/Kafka/S3; superseded by Testcontainers ITs (Phase 12)")
class ServiceApplicationIT {

	@Test
	void contextLoads() {
	}

}


