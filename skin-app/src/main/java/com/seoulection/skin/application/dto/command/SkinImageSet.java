package com.seoulection.skin.application.dto.command;

import java.util.List;

/**
 * 한 번의 피부 분석에 들어가는 사진 묶음 — 정면 1장 + (선택) 좌·우 측면.
 *
 * <p><b>왜 묶음인가:</b> 분석기 입력을 "사진 1장"이 아니라 "사진 묶음"으로 고정해 두면, 분석기
 * 구현체(mock / ailabtools / 자체 모델)를 바꿔도 컨트롤러·서비스는 그대로다. 각 구현체가 이 묶음을
 * 자기 API 모양으로 옮긴다(예: AILabTools는 {@code left_side_image}/{@code right_side_image}).
 *
 * <p><b>측면은 둘 다 있거나 둘 다 없다.</b> 1장(정면만)은 갤러리 업로드와 구버전 앱의 경로이고,
 * 3장은 촬영 경로다. 한쪽만 온 요청은 받지 않는다 — 자체 모델 데이터에 "정면+왼쪽만" 같은
 * 어중간한 조합이 섞이지 않게 한다.
 *
 * <p>⚠️ record의 자동 {@code equals}/{@code hashCode}는 {@code byte[]}를 <b>내용이 아니라 참조로</b>
 * 비교한다. 이 객체는 분석기로 넘기는 봉투일 뿐 비교할 일이 없어 그대로 둔다.
 *
 * @param front 정면 사진(필수)
 * @param left  사용자 기준 왼쪽 얼굴이 보이는 측면 사진. 없으면 {@code null}
 * @param right 사용자 기준 오른쪽 얼굴이 보이는 측면 사진. 없으면 {@code null}
 */
public record SkinImageSet(byte[] front, byte[] left, byte[] right) {

    public SkinImageSet {
        if (front == null || front.length == 0) {
            throw new IllegalArgumentException("Please attach a front-facing selfie.");
        }
        if ((left == null) != (right == null)) {
            throw new IllegalArgumentException("Please attach both left and right side photos.");
        }
    }

    /** 정면 1장만 — 갤러리 업로드·구버전 앱. */
    public static SkinImageSet frontOnly(byte[] front) {
        return new SkinImageSet(front, null, null);
    }

    public boolean hasSides() {
        return left != null;
    }

    /** 들어온 사진의 방향 목록. 원본 보관 시 "몇 장·어느 각도로 분석했나"를 남기는 데 쓴다. */
    public List<String> poses() {
        return hasSides() ? List.of("front", "left", "right") : List.of("front");
    }
}
