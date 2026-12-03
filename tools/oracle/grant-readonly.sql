-- Hak baca untuk user SQL preview FINSTUDIO_RO (docs/database.md).
-- Jalankan sebagai pemilik tabel SETELAH Flyway membuat tabel (bootRun pertama):
--   sqlplus finstudio@//localhost:1521/freepdb1 @tools/oracle/grant-readonly.sql
-- Lokal: semua tabel aplikasi kecuali USERS (berisi hash password) dan riwayat Flyway.
-- Staging/produksi: JANGAN pakai skrip ini; beri SELECT hanya pada tabel data nasabah yang disetujui.

WHENEVER SQLERROR EXIT FAILURE
SET SERVEROUTPUT ON

BEGIN
    FOR t IN (SELECT table_name FROM user_tables
              WHERE table_name NOT IN ('USERS')
                AND table_name NOT LIKE 'flyway%'
                AND table_name NOT LIKE 'FLYWAY%') LOOP
        EXECUTE IMMEDIATE 'GRANT SELECT ON "' || t.table_name || '" TO finstudio_ro';
        DBMS_OUTPUT.PUT_LINE('GRANT SELECT ' || t.table_name);
    END LOOP;
END;
/
EXIT
