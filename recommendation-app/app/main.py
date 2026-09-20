from fastapi import FastAPI

from app.api.recommend import router as recommend_router


app = FastAPI(title="MySeoulection Recommendation Server")

from app.core.config import settings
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
