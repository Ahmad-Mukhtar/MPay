package com.meowpay.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.util.Map;

/**
 * Tests run against the same MySQL version as docker-compose.yml, not H2: InnoDB row locks,
 * CHECK constraints and duplicate-key behaviour are exactly what we need to test.
 *
*/
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    MySQLContainer<?> mysqlContainer() {
        return new MySQLContainer<>(DockerImageName.parse("mysql:8.4"))
                .withTmpFs(Map.of("/var/lib/mysql", "rw"));
    }
}
