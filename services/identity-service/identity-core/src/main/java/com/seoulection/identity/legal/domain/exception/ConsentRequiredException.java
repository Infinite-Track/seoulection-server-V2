package com.seoulection.identity.legal.domain.exception;

import com.seoulection.identity.legal.domain.model.ConsentType;

import java.util.Set;

/** 피부 분석 전에 현재 버전의 필수 동의가 없는 경우. */
public class ConsentRequiredException extends RuntimeException {

    private final Set<ConsentType> missing;

    public ConsentRequiredException(Set<ConsentType> missing) {
        super("Required consent is missing: " + missing);
        this.missing = Set.copyOf(missing);
    }

    public Set<ConsentType> missing() {
        return missing;
    }
}
