-- Seed khusus profil local (Oracle lokal, docs/database.md). Tanpa password asli: kolom password
-- diisi nilai yang bukan hash valid, sehingga user ini tidak bisa dipakai login (memang belum ada endpoint login).
MERGE INTO users t
USING (SELECT '01ARZ3NDEKTSV4RRFFQ69G5FAV' AS user_id FROM dual) s ON (t.user_id = s.user_id)
WHEN NOT MATCHED THEN INSERT (user_id, email, name, password, is_active)
VALUES ('01ARZ3NDEKTSV4RRFFQ69G5FAV', 'mock.user@local.invalid', 'Mock User (local)', '!local-seed-no-login', TRUE);

MERGE INTO data_points t
USING (SELECT 'transaction_amount' AS code FROM dual) s ON (t.data_point_code = s.code)
WHEN NOT MATCHED THEN INSERT (data_point_code, name, description, category, is_active)
VALUES ('transaction_amount', 'Transaction Amount', 'Monetary amount for transactions', 'financial', TRUE);

MERGE INTO data_points t
USING (SELECT 'user_profile' AS code FROM dual) s ON (t.data_point_code = s.code)
WHEN NOT MATCHED THEN INSERT (data_point_code, name, description, category, is_active)
VALUES ('user_profile', 'User Profile', 'Basic customer profile', 'user', TRUE);
