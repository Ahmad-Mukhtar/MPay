package com.meowpay.api.annotation;

import com.meowpay.common.ApiHeaders;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Documents the Idempotency-Key header as required. Spring binds it as optional on purpose, so a
 * missing key reaches {@code IdempotencyKey.of} and gets our INVALID_IDEMPOTENCY_KEY problem
 * instead of a generic missing-header error.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Parameter(in = ParameterIn.HEADER, name = ApiHeaders.IDEMPOTENCY_KEY, required = true,
        description = "Unique per user action, 1-64 printable ASCII characters. Resend the same key to retry safely.")
public @interface IdempotencyKeyHeader {
}
