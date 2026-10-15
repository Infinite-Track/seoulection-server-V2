"""회원 탈퇴 이벤트(identity.user.deleted.v1) 소비 — 이 서비스가 가진 그 사용자의 추천 이력을 지운다.

Java 서비스(skin·product·notification)의 계약 이벤트 팩토리(configuration:kafka 의 ContractEventListenerAutoConfiguration)와
같은 규칙을 Python 으로 옮긴 것이다.

- 본문은 타입 헤더 없는 순수 JSON 이다. ``eventType``·``schemaVersion`` 으로 판단한다(계약 저장소 README).
- 처리에 **성공한 뒤에만** 오프셋을 커밋한다(자동 커밋 끔). 그래서 처리 중에 죽어도 그 메시지는 다시 온다.
- 🔴 실패하면 **건너뛰지 않는다** — 같은 메시지로 되감아(seek) 1초에서 최대 1분까지 간격을 늘려 가며 끝없이 다시 시도한다.
  건너뛴 탈퇴는 개인정보가 영영 남는다. 깨진 메시지면 그 파티션이 거기서 멈춘다(consumer lag 로 발견한다).
- 삭제는 멱등이다 — 이벤트는 최소 1회 오므로 같은 탈퇴가 두 번 와도 안전하다.

스레드 하나로 FastAPI 프로세스 안에서 돈다(app/main.py 의 lifespan). 스레드가 죽으면 ``/health`` 가 503 이 되어 재시작된다.
"""
import json
import logging
import threading
from typing import Callable

from confluent_kafka import Consumer, TopicPartition

from app.db.postgres import get_connection
from app.repository.history_repository import HistoryRepository

log = logging.getLogger(__name__)

EVENT_TYPE = "USER_DELETED"
SCHEMA_VERSION = 1
INITIAL_BACKOFF_SECONDS = 1.0
MAX_BACKOFF_SECONDS = 60.0


def parse_user_id(payload) -> int:
    """계약(v1) 메시지에서 userId 를 꺼낸다. 처리할 수 없는 메시지면 ValueError — 건너뛰지 않고 재시도된다.

    모르는 필드는 무시한다 — 계약상 필드 추가는 같은 버전 안에서 일어날 수 있다.
    """
    message = json.loads(payload)
    if not isinstance(message, dict):
        raise ValueError(f"회원 탈퇴 이벤트가 JSON 객체가 아니다: {payload!r}")
    event_type = message.get("eventType")
    schema_version = message.get("schemaVersion")
    event_id = message.get("eventId")
    if event_type != EVENT_TYPE or schema_version != SCHEMA_VERSION or isinstance(schema_version, bool):
        raise ValueError(f"처리할 수 없는 회원 탈퇴 이벤트: eventType={event_type} schemaVersion={schema_version} eventId={event_id}")
    user_id = message.get("userId")
    # bool 은 int 의 하위 타입이라 따로 막는다(true 가 1 로 통과하지 않게).
    if not isinstance(user_id, int) or isinstance(user_id, bool) or user_id <= 0:
        raise ValueError(f"회원 탈퇴 이벤트에 userId 가 없다: eventId={event_id}")
    return user_id


class UserDeletedConsumer:
    """poll → 해석 → 삭제 → 커밋. 실패하면 되감고 기다렸다가 같은 메시지를 다시 처리한다."""

    def __init__(self, consumer, erase: Callable[[int], None], topic: str,
                 initial_backoff: float = INITIAL_BACKOFF_SECONDS, max_backoff: float = MAX_BACKOFF_SECONDS):
        self.consumer = consumer
        self.erase = erase
        self.topic = topic
        self.initial_backoff = initial_backoff
        self.max_backoff = max_backoff

    def run(self, stop: threading.Event) -> None:
        self.consumer.subscribe([self.topic])
        backoff = self.initial_backoff
        try:
            while not stop.is_set():
                message = self.consumer.poll(1.0)
                if message is None:
                    continue
                if message.error():
                    # 브로커 연결 끊김·토픽 없음 등. 치명적이면(인증 실패 등) 스레드를 끝내 /health 로 드러낸다.
                    if message.error().fatal():
                        raise RuntimeError(f"Kafka 치명적 오류: {message.error()}")
                    log.warning("Kafka 오류 — 계속 시도한다: %s", message.error())
                    continue
                try:
                    user_id = parse_user_id(message.value())
                    self.erase(user_id)
                except Exception:
                    log.exception("회원 탈퇴 처리 실패 — %.0f초 뒤 같은 메시지를 다시 처리한다: topic=%s partition=%s offset=%s",
                                  backoff, message.topic(), message.partition(), message.offset())
                    # 같은 메시지로 되감는다 — 이 파티션에서 이미 받아 둔 뒤 메시지들도 버려지고 여기서부터 다시 온다.
                    self.consumer.seek(TopicPartition(message.topic(), message.partition(), message.offset()))
                    stop.wait(backoff)
                    backoff = min(backoff * 2, self.max_backoff)
                    continue
                self.consumer.commit(message=message, asynchronous=False)
                backoff = self.initial_backoff
        finally:
            self.consumer.close()


def erase_user_data(user_id: int) -> None:
    # with 블록이 끝나면 커밋된다(예외면 롤백).
    with get_connection() as connection:
        deleted = HistoryRepository(connection).delete_all_of(user_id)
    log.info("탈퇴 회원 데이터 정리: userId=%s 추천이력 삭제=%s", user_id, deleted)


class ConsumerRuntime:
    """FastAPI lifespan 이 켜고 끄는 소비 스레드. ``alive`` 가 False 면 /health 가 실패한다."""

    def __init__(self, consumer: UserDeletedConsumer):
        self.consumer = consumer
        self.stop = threading.Event()
        self.thread = threading.Thread(target=self._run, name="user-deleted-consumer", daemon=True)

    def _run(self) -> None:
        try:
            self.consumer.run(self.stop)
        except Exception:
            log.critical("회원 탈퇴 소비 스레드가 죽었다 — /health 가 503 을 준다", exc_info=True)
            raise

    def start(self) -> None:
        self.thread.start()

    def close(self, timeout: float = 10.0) -> None:
        self.stop.set()
        self.thread.join(timeout)

    @property
    def alive(self) -> bool:
        return self.thread.is_alive()


def _enable_info_logging() -> None:
    """이 앱은 로깅 설정이 없어 INFO 가 버려진다(경고 이상만 기본 출력). 정리 기록("누가 언제 지워졌나")은 남아야 하므로
    이 모듈의 로거에만 출력을 붙인다 — 전역 basicConfig 는 httpx 요청 로그까지 INFO 로 쏟아낸다."""
    if not log.handlers:
        handler = logging.StreamHandler()
        handler.setFormatter(logging.Formatter("%(asctime)s %(levelname)s [%(threadName)s] %(name)s: %(message)s"))
        log.addHandler(handler)
        log.setLevel(logging.INFO)
        log.propagate = False


def create_runtime(settings) -> ConsumerRuntime:
    """🔴 KAFKA_BOOTSTRAP_SERVERS 에 기본값이 없다 — 비어 있으면 기동을 실패시킨다(조용히 소비를 안 하지 않게)."""
    if not settings.kafka_bootstrap_servers:
        raise RuntimeError("KAFKA_BOOTSTRAP_SERVERS 가 없다 — 회원 탈퇴 이벤트를 받을 수 없다")
    _enable_info_logging()
    consumer = Consumer({
        "bootstrap.servers": settings.kafka_bootstrap_servers,
        # 🔴 서비스마다 달라야 한다 — 같은 그룹이면 이벤트를 나눠 받아 서로의 몫을 놓친다. 바꾸면 처음부터 다시 읽는다.
        "group.id": settings.kafka_consumer_group_id,
        "client.id": "recommendation-app",
        "enable.auto.commit": False,
        "auto.offset.reset": "earliest",
    })
    return ConsumerRuntime(UserDeletedConsumer(consumer, erase_user_data, settings.user_deleted_topic))
