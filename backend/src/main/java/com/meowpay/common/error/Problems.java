package com.meowpay.common.error;

import org.springframework.http.ProblemDetail;

/** Builds the API's problem-details body: RFC 9457 fields plus our {@code code}. */
public final class Problems {

    static final String CODE_PROPERTY = "code";

    private Problems() {
    }

    public static ProblemDetail of(ErrorCode code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(code.status(), detail);
        problem.setTitle(code.title());
        problem.setProperty(CODE_PROPERTY, code.name());
        return problem;
    }
}
