from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.responses import JSONResponse

from app.api.recommend import router as recommend_router
from app.core.config import settings
from app.events.user_deleted import create_runtime


@asynccontextmanager
async def lifespan(app: FastAPI):
    # 회원 탈퇴 이벤트 소비 스레드. ⚠️ TestClient 를 with 없이 쓰면 lifespan 이 돌지 않아 테스트에는 뜨지 않는다.
    runtime = create_runtime(settings) if settings.user_deleted_consumer_enabled else None
    app.state.user_deleted_consumer = runtime
    if runtime:
        runtime.start()
    try:
        yield
    finally:
        if runtime:
            runtime.close()


app = FastAPI(title="MySeoulection Recommendation Server", lifespan=lifespan)

from app.core.errors import ServiceError, service_error_handler
from app.api.member import router as member_router
from fastapi.exceptions import RequestValidationError

app.add_exception_handler(ServiceError, service_error_handler)
@app.exception_handler(RequestValidationError)
async def validation_error(request, error):
    return await service_error_handler(request, ServiceError(400, "INVALID_INPUT", "Please check your request."))
app.include_router(member_router)
from app.api.guest import router as guest_router
app.include_router(guest_router)
from app.api.internal import router as internal_router
app.include_router(internal_router)
if settings.enable_legacy_engine_api:
    app.include_router(recommend_router)


@app.get("/health")
def health():
    # 소비 스레드가 죽었으면 실패시켜 재시작되게 한다 — API 만 살아 있으면 탈퇴 정리가 멈춘 걸 아무도 모른다.
    runtime = getattr(app.state, "user_deleted_consumer", None)
    if runtime is not None and not runtime.alive:
        return JSONResponse(status_code=503, content={"status": "user-deleted-consumer-down"})
    return {"status": "ok"}
from psycopg import Error as DatabaseError
from redis.exceptions import RedisError
import logging

@app.exception_handler(DatabaseError)
@app.exception_handler(RedisError)
async def infrastructure_error(request, error):
    logging.getLogger(__name__).exception("Recommendation dependency failed", exc_info=error)
    return await service_error_handler(request, ServiceError(503,"SERVICE_UNAVAILABLE","Please try again shortly."))

@app.exception_handler(Exception)
async def unexpected_error(request, error):
    logging.getLogger(__name__).exception("Unexpected recommendation failure", exc_info=error)
    return await service_error_handler(request, ServiceError(500,"INTERNAL_ERROR","Something went wrong."))
