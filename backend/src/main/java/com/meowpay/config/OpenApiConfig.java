package com.meowpay.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** API description served at /v3/api-docs, with Swagger UI at /swagger-ui.html. */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI meowPayOpenApi() {
        return new OpenAPI().info(new Info()
                .title("MeowPay API")
                .version("v1")
                .description("""
                        Cats, treats and transfers. Amounts are whole treats. Errors are RFC 9457 \
                        problem details with a stable `code`. Money-moving POSTs need an \
                        Idempotency-Key header; a retry with the same key and body returns the \
                        original result with `Idempotent-Replayed: true`."""));
    }
}
