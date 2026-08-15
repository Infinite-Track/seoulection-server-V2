from fastapi import FastAPI

from app.api.recommend import router as recommend_router


app = FastAPI(title="MySeoulection Recommendation Server")

app.include_router(recommend_router)


@app.get("/health")
def health():
    return {"status": "ok"}