import unittest
from unittest.mock import MagicMock

from app.repository.product_repository import ProductRepository


class ProductRepositoryTest(unittest.TestCase):
    def test_reads_normalized_scores_joined_with_catalog_from_postgres(self):
        connection = MagicMock()
        cursor = MagicMock()
        connection.cursor.return_value.__enter__.return_value = cursor
        cursor.fetchall.return_value = [
            {
                "product_id": "product-1",
                "product_name": "calming serum",
                "brand": "P.CALM",
                "category": "Serum",
            }
        ]

        products = ProductRepository(connection).find_all(limit=25)

        self.assertEqual("product-1", products[0]["product_id"])
        query, parameters = cursor.execute.call_args.args
        self.assertIn("FROM products_normalized", query)
        self.assertIn("JOIN products_catalog", query)
        self.assertEqual((25,), parameters)


if __name__ == "__main__":
    unittest.main()
