package com.seoulection.notification.application.port.in;

/**
 * 마지막 피부분석이 오래돼 다시 분석할 수 있다고 알린다(skin.analysis.expired.v1).
 *
 * <p>몇 번 불러도 결과가 같다(멱등). 같은 리포트·같은 순번이 다시 오면 알림을 새로 만들지 않고, 발송도 하지 않는다.
 *
 * @param lastReportId     마지막 리포트 식별자 — skin 이 정한다. 순번과 함께 중복 판정의 근거다.
 * @param reminderSequence 그 리포트에 대한 몇 번째 재알림인지(1부터).
 * @param thresholdDays    분석 후 며칠이 지나면 다시 할 수 있는지 — 문구에 쓴다.
 */
public interface NotifySkinAnalysisReminderUseCase {

    void notifyReminder(long userId, String lastReportId, int reminderSequence, int thresholdDays);
}
