-- Baseline skema fin-studio untuk Oracle 23ai/26ai (docs/database.md).
-- Setara db/migration/postgresql/V1__baseline.sql. Pemetaan tipe:
--   VARCHAR(n) -> VARCHAR2(n CHAR)       TEXT -> CLOB (entity: length = Length.LONG32)
--   BOOLEAN    -> BOOLEAN (native 23ai+)  JSON/JSONB -> JSON (native 21c+)
--   TIMESTAMP [WITH TIME ZONE] -> TIMESTAMP(6) [WITH TIME ZONE]
--   DEFAULT now() -> DEFAULT LOCALTIMESTAMP (zona waktu sesi = JVM, bukan OS server DB)
-- Oracle 19c TIDAK didukung file ini (BOOLEAN dan JSON native). Lihat keputusan O1.
-- Setiap perubahan skema WAJIB ditulis juga di db/migration/postgresql selama PostgreSQL masih dipakai (O2).

CREATE TABLE data_points (
    data_point_code VARCHAR2(100 CHAR) NOT NULL,
    name            VARCHAR2(255 CHAR) NOT NULL,
    description     CLOB,
    category        VARCHAR2(50 CHAR),
    is_active       BOOLEAN            NOT NULL,
    created_at      TIMESTAMP(6) DEFAULT LOCALTIMESTAMP NOT NULL,
    updated_at      TIMESTAMP(6) DEFAULT LOCALTIMESTAMP NOT NULL,
    CONSTRAINT pk_data_points PRIMARY KEY (data_point_code)
);
CREATE INDEX ix_data_points_category ON data_points (category);
CREATE INDEX ix_data_points_is_active ON data_points (is_active);

CREATE TABLE users (
    user_id    VARCHAR2(26 CHAR)  NOT NULL,
    email      VARCHAR2(255 CHAR) NOT NULL,
    name       VARCHAR2(100 CHAR) NOT NULL,
    password   VARCHAR2(255 CHAR) NOT NULL,
    is_active  BOOLEAN            NOT NULL,
    created_at TIMESTAMP(6) DEFAULT LOCALTIMESTAMP NOT NULL,
    updated_at TIMESTAMP(6) DEFAULT LOCALTIMESTAMP NOT NULL,
    CONSTRAINT pk_users PRIMARY KEY (user_id)
);
CREATE UNIQUE INDEX ix_users_email ON users (email);

CREATE TABLE api_references (
    api_reference_id VARCHAR2(26 CHAR)  NOT NULL,
    data_point_code  VARCHAR2(100 CHAR) NOT NULL,
    name             VARCHAR2(255 CHAR) NOT NULL,
    uri              VARCHAR2(500 CHAR) NOT NULL,
    http_method      VARCHAR2(10 CHAR)  NOT NULL,
    request_example  CLOB,
    response_example CLOB               NOT NULL,
    description      CLOB,
    is_active        BOOLEAN            NOT NULL,
    created_at       TIMESTAMP(6) DEFAULT LOCALTIMESTAMP NOT NULL,
    updated_at       TIMESTAMP(6) DEFAULT LOCALTIMESTAMP NOT NULL,
    CONSTRAINT pk_api_references PRIMARY KEY (api_reference_id),
    CONSTRAINT fk_api_references_data_point FOREIGN KEY (data_point_code) REFERENCES data_points (data_point_code)
);
CREATE INDEX ix_api_references_data_point_code ON api_references (data_point_code);
CREATE INDEX ix_api_references_is_active ON api_references (is_active);

CREATE TABLE html_references (
    html_reference_id VARCHAR2(26 CHAR)  NOT NULL,
    data_point_code   VARCHAR2(100 CHAR) NOT NULL,
    name              VARCHAR2(255 CHAR) NOT NULL,
    html_content      CLOB               NOT NULL,
    css_content       CLOB,
    js_content        CLOB,
    description       CLOB,
    preview_image_url VARCHAR2(500 CHAR),
    is_active         BOOLEAN            NOT NULL,
    created_at        TIMESTAMP(6) DEFAULT LOCALTIMESTAMP NOT NULL,
    updated_at        TIMESTAMP(6) DEFAULT LOCALTIMESTAMP NOT NULL,
    CONSTRAINT pk_html_references PRIMARY KEY (html_reference_id),
    CONSTRAINT fk_html_references_data_point FOREIGN KEY (data_point_code) REFERENCES data_points (data_point_code)
);
CREATE INDEX ix_html_references_data_point_code ON html_references (data_point_code);
CREATE INDEX ix_html_references_is_active ON html_references (is_active);

CREATE TABLE widgets (
    widget_id          VARCHAR2(26 CHAR)  NOT NULL,
    user_id            VARCHAR2(26 CHAR)  NOT NULL,
    name               VARCHAR2(255 CHAR) NOT NULL,
    description        CLOB,
    status             VARCHAR2(50 CHAR)  NOT NULL,
    current_version_id VARCHAR2(26 CHAR),
    created_at         TIMESTAMP(6) DEFAULT LOCALTIMESTAMP NOT NULL,
    updated_at         TIMESTAMP(6) DEFAULT LOCALTIMESTAMP NOT NULL,
    gemini_session_id  VARCHAR2(255 CHAR),
    CONSTRAINT pk_widgets PRIMARY KEY (widget_id),
    CONSTRAINT fk_widgets_user FOREIGN KEY (user_id) REFERENCES users (user_id)
);
CREATE INDEX ix_widgets_status ON widgets (status);
CREATE INDEX ix_widgets_user_id ON widgets (user_id);
CREATE INDEX ix_widgets_gemini_session_id ON widgets (gemini_session_id);
CREATE INDEX ix_widgets_user_status_updated ON widgets (user_id, status, updated_at DESC);
CREATE INDEX ix_widgets_user_updated ON widgets (user_id, updated_at DESC);
CREATE INDEX ix_widgets_updated_at ON widgets (updated_at);

CREATE TABLE chat_messages (
    message_id VARCHAR2(26 CHAR) NOT NULL,
    widget_id  VARCHAR2(26 CHAR) NOT NULL,
    user_id    VARCHAR2(26 CHAR) NOT NULL,
    role       VARCHAR2(20 CHAR) NOT NULL,
    content    CLOB              NOT NULL,
    metadata   JSON,
    created_at TIMESTAMP(6) DEFAULT LOCALTIMESTAMP NOT NULL,
    CONSTRAINT pk_chat_messages PRIMARY KEY (message_id),
    CONSTRAINT fk_chat_messages_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT fk_chat_messages_widget FOREIGN KEY (widget_id) REFERENCES widgets (widget_id)
);
CREATE INDEX ix_chat_messages_user_id ON chat_messages (user_id);
CREATE INDEX ix_chat_messages_widget_id ON chat_messages (widget_id);

CREATE TABLE widget_versions (
    version_id         VARCHAR2(26 CHAR) NOT NULL,
    widget_id          VARCHAR2(26 CHAR) NOT NULL,
    chat_message_id    VARCHAR2(26 CHAR),
    version_number     NUMBER(10, 0)     NOT NULL,
    html_content       CLOB              NOT NULL,
    rules_sql          CLOB,
    created_by_user_id VARCHAR2(26 CHAR) NOT NULL,
    created_at         TIMESTAMP(6) DEFAULT LOCALTIMESTAMP NOT NULL,
    is_active          BOOLEAN DEFAULT FALSE NOT NULL,
    type               VARCHAR2(50 CHAR),
    CONSTRAINT pk_widget_versions PRIMARY KEY (version_id),
    CONSTRAINT fk_widget_versions_user FOREIGN KEY (created_by_user_id) REFERENCES users (user_id),
    CONSTRAINT fk_widget_versions_widget FOREIGN KEY (widget_id) REFERENCES widgets (widget_id)
);
CREATE INDEX ix_widget_versions_widget_id ON widget_versions (widget_id);
CREATE INDEX ix_widget_versions_is_active ON widget_versions (is_active);

CREATE TABLE version_data_points (
    version_id      VARCHAR2(26 CHAR)  NOT NULL,
    data_point_code VARCHAR2(100 CHAR) NOT NULL,
    CONSTRAINT pk_version_data_points PRIMARY KEY (version_id, data_point_code),
    CONSTRAINT fk_version_data_points_version FOREIGN KEY (version_id) REFERENCES widget_versions (version_id)
);

CREATE TABLE carding_version (
    carding_id         VARCHAR2(26 CHAR) NOT NULL,
    widget_id          VARCHAR2(26 CHAR) NOT NULL,
    chat_message_id    VARCHAR2(26 CHAR),
    version_number     NUMBER(10, 0)     NOT NULL,
    json_content       JSON,
    rules_sql          CLOB,
    is_active          BOOLEAN DEFAULT FALSE NOT NULL,
    created_by_user_id VARCHAR2(26 CHAR) NOT NULL,
    created_at         TIMESTAMP(6) WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_carding_version PRIMARY KEY (carding_id),
    CONSTRAINT fk_carding_version_widget FOREIGN KEY (widget_id) REFERENCES widgets (widget_id),
    CONSTRAINT fk_carding_version_chat_message FOREIGN KEY (chat_message_id) REFERENCES chat_messages (message_id),
    CONSTRAINT fk_carding_version_user FOREIGN KEY (created_by_user_id) REFERENCES users (user_id)
);
CREATE INDEX ix_carding_version_widget_id ON carding_version (widget_id);
-- Pengganti unique partial index PostgreSQL "... WHERE is_active = true": baris non-aktif menghasilkan NULL
-- dan tidak ikut dihitung unik.
CREATE UNIQUE INDEX ix_carding_version_widget_id_active_unique
    ON carding_version (CASE WHEN is_active = TRUE THEN widget_id END);
