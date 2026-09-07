package com.seoulection.common.experiment;

/** 평가 실패를 실제 false 값과 구분한다. 허용 여부는 소비 서비스가 결정한다. */
public record FlagEvaluation(Status status, Object value) {
    public enum Status { SUCCESS, MISSING, DISABLED, INVALID_INPUT, FAILED }

    public FlagEvaluation {
        java.util.Objects.requireNonNull(status);
        if ((status == Status.SUCCESS) != (value != null)) {
            throw new IllegalArgumentException("Only successful evaluations must have a value");
        }
    }

    public static FlagEvaluation resolved(Object value) {
        return value == null ? unavailable(Status.MISSING) : new FlagEvaluation(Status.SUCCESS, value);
    }

    public static FlagEvaluation unavailable(Status status) {
        return new FlagEvaluation(status, null);
    }
}
