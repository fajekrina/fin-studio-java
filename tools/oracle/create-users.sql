-- Membuat user aplikasi fin-studio di PDB lokal (docs/database.md).
-- Jalankan di terminal sendiri (password diminta interaktif, tidak tersimpan di file):
--   sqlplus sys@//localhost:1521/freepdb1 as sysdba @tools/oracle/create-users.sql
-- Lalu isi password yang sama ke .env (DB_PASSWORD, TEST_DB_PASSWORD, SQL_PREVIEW_DB_PASSWORD).
-- Aman diulang: user yang sudah ada dilewati.

WHENEVER SQLERROR EXIT FAILURE
SET VERIFY OFF
SET SERVEROUTPUT ON

ACCEPT app_pwd  CHAR PROMPT 'Password FINSTUDIO      : ' HIDE
ACCEPT test_pwd CHAR PROMPT 'Password FINSTUDIO_TEST : ' HIDE
ACCEPT ro_pwd   CHAR PROMPT 'Password FINSTUDIO_RO   : ' HIDE

DECLARE
    PROCEDURE create_user(p_name VARCHAR2, p_pwd VARCHAR2, p_owner BOOLEAN) IS
        n PLS_INTEGER;
    BEGIN
        SELECT COUNT(*) INTO n FROM dba_users WHERE username = p_name;
        IF n > 0 THEN
            DBMS_OUTPUT.PUT_LINE(p_name || ' sudah ada, dilewati');
            RETURN;
        END IF;
        IF p_owner THEN
            EXECUTE IMMEDIATE 'CREATE USER ' || p_name || ' IDENTIFIED BY "' || p_pwd
                || '" DEFAULT TABLESPACE users QUOTA UNLIMITED ON users';
            EXECUTE IMMEDIATE 'GRANT CREATE SESSION, CREATE TABLE, CREATE VIEW, CREATE SEQUENCE, CREATE SYNONYM, CREATE PROCEDURE TO ' || p_name;
        ELSE
            EXECUTE IMMEDIATE 'CREATE USER ' || p_name || ' IDENTIFIED BY "' || p_pwd || '"';
            EXECUTE IMMEDIATE 'GRANT CREATE SESSION TO ' || p_name;
        END IF;
        DBMS_OUTPUT.PUT_LINE(p_name || ' dibuat');
    END;
BEGIN
    create_user('FINSTUDIO', '&app_pwd', TRUE);
    create_user('FINSTUDIO_TEST', '&test_pwd', TRUE);
    create_user('FINSTUDIO_RO', '&ro_pwd', FALSE);
END;
/

-- GRANT SELECT untuk FINSTUDIO_RO diberikan setelah Flyway membuat tabel: tools/oracle/grant-readonly.sql
EXIT
