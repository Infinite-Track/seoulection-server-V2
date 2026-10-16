"""회원 탈퇴 이벤트 소비 — 해석 규칙과 "실패하면 건너뛰지 않고 되감아 재시도" 정책.

Kafka 없이 가짜 consumer 로 본다. 실제 브로커로의 확인은 로컬 compose 에서 한다(README "회원 탈퇴 이벤트").
"""
import json
import threading
from unittest.mock import MagicMock

import pytest
from fastapi.testclient import TestClient

from app.events.user_deleted import UserDeletedConsumer, create_runtime, parse_user_id
from app.main import app


def payload(**overrides):
    body = {"eventId": "6f1c2b9e-3d4a-4f7b-9c1e-2a5b8d7e0f13", "eventType": "USER_DELETED", "schemaVersion": 1,
            "occurredAt": "2026-10-15T09:30:00Z", "userId": 123}
    body.update(overrides)
    return json.dumps({k: v for k, v in body.items() if v is not None}).encode()


def test_parses_contract_v1_and_ignores_unknown_fields():
    assert parse_user_id(payload(newField="later")) == 123


@pytest.mark.parametrize("raw", [
    payload(eventType="USER_WITHDRAWN"),
    payload(schemaVersion=2),
    payload(schemaVersion=True),
    payload(userId=None),
    payload(userId=0),
    payload(userId=True),
    payload(userId="123"),
    b"not json",
    b"[]",
])
def test_rejects_messages_it_cannot_handle(raw):
    with pytest.raises(ValueError):
        parse_user_id(raw)


class FakeMessage:
    def __init__(self, offset, value):
        self._offset, self._value = offset, value

    def error(self):
        return None

    def topic(self):
        return "identity.user.deleted.v1"

    def partition(self):
        return 0

    def offset(self):
        return self._offset

    def value(self):
        return self._value


class FakeConsumer:
    """한 파티션을 흉내 낸다 — seek 하면 그 오프셋부터 다시 내준다. 다 내주면 stop 을 건다."""

    def __init__(self, messages, stop):
        self.messages, self.stop = messages, stop
        self.position = 0
        self.committed, self.seeks, self.closed = [], [], False

    def subscribe(self, topics):
        self.topics = topics

    def poll(self, timeout):
        if self.position >= len(self.messages):
            self.stop.set()
            return None
        message = self.messages[self.position]
        self.position += 1
        return message

    def seek(self, partition):
        self.seeks.append(partition.offset)
        self.position = next(i for i, m in enumerate(self.messages) if m.offset() == partition.offset)

    def commit(self, message, asynchronous):
        assert asynchronous is False, "처리 성공을 확인한 뒤 동기로 커밋해야 한다"
        self.committed.append(message.offset())

    def close(self):
        self.closed = True


def test_commits_only_after_successful_erase():
    stop = threading.Event()
    erased = []
    fake = FakeConsumer([FakeMessage(0, payload(userId=1)), FakeMessage(1, payload(userId=2))], stop)

    UserDeletedConsumer(fake, erased.append, "identity.user.deleted.v1").run(stop)

    assert erased == [1, 2]
    assert fake.committed == [0, 1]
    assert fake.topics == ["identity.user.deleted.v1"]
    assert fake.closed


def test_failure_is_retried_from_the_same_offset_not_skipped():
    """🔴 실패한 탈퇴를 건너뛰면 개인정보가 영영 남는다 — 같은 메시지로 되감아 다시 처리해야 한다."""
    stop = threading.Event()
    erase = MagicMock(side_effect=[RuntimeError("DB down"), None, None])
    fake = FakeConsumer([FakeMessage(0, payload(userId=1)), FakeMessage(1, payload(userId=2))], stop)

    UserDeletedConsumer(fake, erase, "identity.user.deleted.v1", initial_backoff=0).run(stop)

    assert [c.args[0] for c in erase.call_args_list] == [1, 1, 2]
    assert fake.seeks == [0]
    assert fake.committed == [0, 1], "실패한 회차에는 커밋하지 않고, 성공한 뒤에만 커밋한다"


def test_unparseable_message_blocks_instead_of_being_skipped():
    """깨진 메시지는 커밋되지 않고 같은 자리에서 계속 재시도된다(파티션이 멈춘다 — lag 로 발견한다)."""
    stop = threading.Event()
    erased = []
    fake = FakeConsumer([FakeMessage(0, b"garbage"), FakeMessage(1, payload(userId=2))], stop)
    attempts = {"n": 0}
    original_seek = fake.seek

    def seek_and_stop_after_three(partition):
        attempts["n"] += 1
        original_seek(partition)
        if attempts["n"] >= 3:
            stop.set()

    fake.seek = seek_and_stop_after_three

    UserDeletedConsumer(fake, erased.append, "identity.user.deleted.v1", initial_backoff=0).run(stop)

    assert erased == []
    assert fake.committed == []


def test_missing_bootstrap_servers_fails_startup():
    settings = MagicMock(kafka_bootstrap_servers="")
    with pytest.raises(RuntimeError):
        create_runtime(settings)


def test_health_fails_when_consumer_thread_is_dead():
    client = TestClient(app)
    app.state.user_deleted_consumer = MagicMock(alive=False)
    try:
        assert client.get("/health").status_code == 503
        app.state.user_deleted_consumer = MagicMock(alive=True)
        assert client.get("/health").status_code == 200
    finally:
        app.state.user_deleted_consumer = None
