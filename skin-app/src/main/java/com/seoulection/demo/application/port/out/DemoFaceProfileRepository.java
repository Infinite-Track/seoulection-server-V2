package com.seoulection.demo.application.port.out;

import com.seoulection.demo.domain.entity.DemoFaceProfile;

import java.util.List;

/** 데모 얼굴 저장소 포트. 어드민이 쓰고 skin-app 은 읽기만 한다. */
public interface DemoFaceProfileRepository {

    /** 활성 얼굴을 노출 순서로. */
    List<DemoFaceProfile> findActiveOrdered();

    /** 코드로 활성 얼굴을 찾는다. 모르는 코드·비활성은 빠진다(호출자가 빠진 코드를 거부한다). */
    List<DemoFaceProfile> findActiveByCodes(List<String> codes);
}
