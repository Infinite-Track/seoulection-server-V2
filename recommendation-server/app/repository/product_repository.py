from app.core.config import settings

class ProductRepository:
    def __init__(self, db):
        self.collection = db[settings.products_collection]

    def find_all(self, limit: int = 500):
        cursor = self.collection.find({}).limit(limit)
        return list(cursor)