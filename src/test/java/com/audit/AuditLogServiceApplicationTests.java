package com.audit;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Integration test for application context loading.
 * Requires Testcontainers (Docker) to be available.
 * Disabled by default - run manually with: mvn test -Dtest=AuditLogServiceApplicationTests
 */
@SpringBootTest
@ActiveProfiles("test")
@Disabled("Requires Docker/Testcontainers - run integration tests separately")
class AuditLogServiceApplicationTests {

    @Test
    void contextLoads() {
        // Verify that the Spring context loads successfully
    }
}
