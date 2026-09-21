package com.seoulection.skin.application.port.out;

/**
 * 피부 분석 전에 <b>필수 동의 여부를 확인하는 포트</b>.
 *
 * <p><b>왜 포트인가:</b> 동의 정보의 주인은 identity 쪽이다. 지금은 같은 애플리케이션 안에 있어
 * 직접 호출하면 되지만, 서비스가 분리되면 <b>네트워크 호출</b>이 된다. 그때 바뀌어야 하는 것은
 * 이 인터페이스의 구현 하나뿐이고, 컨트롤러와 분석 흐름은 손대지 않는다.
 *
 * <p>🔴 <b>확인에 실패하면 분석을 진행시키지 말 것</b>(fail-closed). 통과시키면 동의 없는 상태로
 * 유료 외부 호출이 나간다. 구현이 예외를 던지면 그대로 전파되게 두고, 삼키지 않는다.
 */
public interface ConsentGate {

    /**
     * 이 사용자가 피부 분석에 필요한 동의를 모두 마쳤는지 확인한다.
     *
     * <p>마치지 않았으면 예외를 던진다. 정상 반환은 "확인했고 문제없다"는 뜻이다.
     */
    void requireSkinAnalysisConsents(Long userId);
}
