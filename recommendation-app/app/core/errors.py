from fastapi.responses import JSONResponse

class ServiceError(Exception):
    def __init__(self, status, code, message):
        self.status, self.code, self.message = status, code, message

async def service_error_handler(request, error):
    return JSONResponse(status_code=error.status, headers=getattr(error,"headers",None), content={"success": False, "data": None,
        "error": {"code": error.code, "message": error.message}})
