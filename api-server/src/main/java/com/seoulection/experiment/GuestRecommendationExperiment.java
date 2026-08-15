package com.seoulection.experiment;

/** 비회원 추천 허용 여부를 정하는 서버 권위의 실험 경계. */
public interface GuestRecommendationExperiment extends AutoCloseable {

    String DEFAULT_FLAG_KEY = "guest-recommendation-access";

    Assignment evaluate(String distinctId);

    @Override
    default void close() {
        // PostHog가 비활성인 fallback 구현은 닫을 자원이 없다.
    }

    enum Variant {
        CONTROL,
        TEST
    }

    record Assignment(Variant variant) {
        public boolean allowsGuestRecommendation() {
            return variant == Variant.TEST;
        }

        public static Assignment control() {
            return new Assignment(Variant.CONTROL);
        }

        public static Assignment test() {
            return new Assignment(Variant.TEST);
        }
    }
}
