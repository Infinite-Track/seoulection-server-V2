from psycopg.rows import dict_row


class ProductRepository:
    def __init__(self, connection):
        self.connection = connection

    def find_all(self, limit: int = 500):
        with self.connection.cursor(row_factory=dict_row) as cursor:
            cursor.execute(
                """
                SELECT
                    normalized.product_id,
                    catalog.name AS product_name,
                    catalog.brand,
                    catalog.category,
                    normalized.dark_circle,
                    normalized.wrinkle,
                    normalized.oily_intensity,
                    normalized.pores,
                    normalized.blackhead,
                    normalized.acne,
                    normalized.sensitivity,
                    normalized.melanin,
                    normalized.water,
                    normalized.rough,
                    normalized.red_spot,
                    normalized.skin_type_dry,
                    normalized.skin_type_combination,
                    normalized.skin_type_normal,
                    normalized.skin_type_oily,
                    normalized.allergen_risk,
                    normalized.pregnancy_risk,
                    normalized.comedogenicity_risk,
                    normalized.fragrance_risk,
                    normalized.irritancy_risk
                FROM products_normalized normalized
                JOIN products_catalog catalog
                  ON catalog.id = normalized.product_id
                LIMIT %s
                """,
                (limit,),
            )
            return cursor.fetchall()
