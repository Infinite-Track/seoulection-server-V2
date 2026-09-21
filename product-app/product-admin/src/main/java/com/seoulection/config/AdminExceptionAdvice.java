package com.seoulection.config;

import com.seoulection.configuration.web.CommonWebExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 어드민 API 의 HTTP 오류 매핑. 어드민은 도메인 예외 대신 {@code ResponseStatusException} 을 던지므로
 * 부모가 제공하는 공통 처리(검증·JSON 파싱·상태코드 예외·최종 500)만으로 충분하다.
 */
@RestControllerAdvice
public class AdminExceptionAdvice extends CommonWebExceptionHandler {
}
