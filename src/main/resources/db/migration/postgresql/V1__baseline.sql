-- Baseline skema fin-studio (PostgreSQL), setara Alembic head 87b3ea56d535.
--
-- PENTING: file ini DITURUNKAN dari file migrasi Alembic, bukan dari pg_dump produksi.
-- Sebelum dipakai di staging/produksi, bandingkan dengan `pg_dump --schema-only --no-owner` produksi
-- (job CI schema-equivalence) dan ganti isinya bila ada selisih (misalnya tabel analytics/customers).
-- Tabel alembic_version / alembic_fixtures sengaja tidak dibuat (milik tooling Alembic).

CREATE TABLE data_points (
    data_point_code VARCHAR(100) NOT NULL,
    name            VARCHAR(255) NOT NULL,
    description     TEXT,
    category        VARCHAR(50),
    is_active       BOOLEAN      NOT NULL,
    created_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT now() NOT NULL,
    updated_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT now() NOT NULL,
    PRIMARY KEY (data_point_code)
);
CREATE INDEX ix_data_points_category ON data_points (category);
CREATE INDEX ix_data_points_is_active ON data_points (is_active);

CREATE TABLE users (
    user_id    VARCHAR(26)  NOT NULL,
    email      VARCHAR(255) NOT NULL,
    name       VARCHAR(100) NOT NULL,
    password   VARCHAR(255) NOT NULL,
    is_active  BOOLEAN      NOT NULL,
    created_at TIMESTAMP WITHOUT TIME ZONE DEFAULT now() NOT NULL,
    updated_at TIMESTAMP WITHOUT TIME ZONE DEFAULT now() NOT NULL,
    PRIMARY KEY (user_id)
);
CREATE UNIQUE INDEX ix_users_email ON users (email);

CREATE TABLE api_references (
    api_reference_id VARCHAR(26)  NOT NULL,
    data_point_code  VARCHAR(100) NOT NULL,
    name             VARCHAR(255) NOT NULL,
    uri              VARCHAR(500) NOT NULL,
    http_method      VARCHAR(10)  NOT NULL,
    request_example  TEXT,
    response_example TEXT         NOT NULL,
    description      TEXT,
    is_active        BOOLEAN      NOT NULL,
    created_at       TIMESTAMP WITHOUT TIME ZONE DEFAULT now() NOT NULL,
    updated_at       TIMESTAMP WITHOUT TIME ZONE DEFAULT now() NOT NULL,
    PRIMARY KEY (api_reference_id),
    FOREIGN KEY (data_point_code) REFERENCES data_points (data_point_code)
);
CREATE INDEX ix_api_references_data_point_code ON api_references (data_point_code);
CREATE INDEX ix_api_references_is_active ON api_references (is_active);

CREATE TABLE html_references (
    html_reference_id VARCHAR(26)  NOT NULL,
    data_point_code   VARCHAR(100) NOT NULL,
    name              VARCHAR(255) NOT NULL,
    html_content      TEXT         NOT NULL,
    css_content       TEXT,
    js_content        TEXT,
    description       TEXT,
    preview_image_url VARCHAR(500),
    is_active         BOOLEAN      NOT NULL,
    created_at        TIMESTAMP WITHOUT TIME ZONE DEFAULT now() NOT NULL,
    updated_at        TIMESTAMP WITHOUT TIME ZONE DEFAULT now() NOT NULL,
    PRIMARY KEY (html_reference_id),
    FOREIGN KEY (data_point_code) REFERENCES data_points (data_point_code)
);
CREATE INDEX ix_html_references_data_point_code ON html_references (data_point_code);
CREATE INDEX ix_html_references_is_active ON html_references (is_active);

CREATE TABLE widgets (
    widget_id          VARCHAR(26)  NOT NULL,
    user_id            VARCHAR(26)  NOT NULL,
    name               VARCHAR(255) NOT NULL,
    description        TEXT,
    status             VARCHAR(50)  NOT NULL,
    current_version_id VARCHAR(26),
    created_at         TIMESTAMP WITHOUT TIME ZONE DEFAULT now() NOT NULL,
    updated_at         TIMESTAMP WITHOUT TIME ZONE DEFAULT now() NOT NULL,
    gemini_session_id  VARCHAR(255),
    PRIMARY KEY (widget_id),
    FOREIGN KEY (user_id) REFERENCES users (user_id)
);
CREATE INDEX ix_widgets_status ON widgets (status);
CREATE INDEX ix_widgets_user_id ON widgets (user_id);
CREATE INDEX ix_widgets_gemini_session_id ON widgets (gemini_session_id);
CREATE INDEX ix_widgets_user_status_updated ON widgets (user_id, status, updated_at DESC);
CREATE INDEX ix_widgets_user_updated ON widgets (user_id, updated_at DESC);
CREATE INDEX ix_widgets_updated_at ON widgets (updated_at);

CREATE TABLE chat_messages (
    message_id VARCHAR(26) NOT NULL,
    widget_id  VARCHAR(26) NOT NULL,
    user_id    VARCHAR(26) NOT NULL,
    role       VARCHAR(20) NOT NULL,
    content    TEXT        NOT NULL,
    metadata   JSON,
    created_at TIMESTAMP WITHOUT TIME ZONE DEFAULT now() NOT NULL,
    PRIMARY KEY (message_id),
    FOREIGN KEY (user_id) REFERENCES users (user_id),
    FOREIGN KEY (widget_id) REFERENCES widgets (widget_id)
);
CREATE INDEX ix_chat_messages_user_id ON chat_messages (user_id);
CREATE INDEX ix_chat_messages_widget_id ON chat_messages (widget_id);

CREATE TABLE widget_versions (
    version_id         VARCHAR(26) NOT NULL,
    widget_id          VARCHAR(26) NOT NULL,
    chat_message_id    VARCHAR(26),
    version_number     INTEGER     NOT NULL,
    html_content       TEXT        NOT NULL,
    rules_sql          TEXT,
    created_by_user_id VARCHAR(26) NOT NULL,
    created_at         TIMESTAMP WITHOUT TIME ZONE DEFAULT now() NOT NULL,
    is_active          BOOLEAN DEFAULT false NOT NULL,
    type               VARCHAR(50),
    PRIMARY KEY (version_id),
    FOREIGN KEY (created_by_user_id) REFERENCES users (user_id),
    FOREIGN KEY (widget_id) REFERENCES widgets (widget_id)
);
CREATE INDEX ix_widget_versions_widget_id ON widget_versions (widget_id);
CREATE INDEX ix_widget_versions_is_active ON widget_versions (is_active);

CREATE TABLE version_data_points (
    version_id      VARCHAR(26)  NOT NULL,
    data_point_code VARCHAR(100) NOT NULL,
    PRIMARY KEY (version_id, data_point_code),
    FOREIGN KEY (version_id) REFERENCES widget_versions (version_id)
);

CREATE TABLE carding_version (
    carding_id         VARCHAR(26) NOT NULL,
    widget_id          VARCHAR(26) NOT NULL,
    chat_message_id    VARCHAR(26),
    version_number     INTEGER     NOT NULL,
    json_content       JSONB,
    rules_sql          TEXT,
    is_active          BOOLEAN DEFAULT false NOT NULL,
    created_by_user_id VARCHAR(26) NOT NULL,
    created_at         TIMESTAMP WITH TIME ZONE DEFAULT now() NOT NULL,
    PRIMARY KEY (carding_id),
    FOREIGN KEY (widget_id) REFERENCES widgets (widget_id),
    FOREIGN KEY (chat_message_id) REFERENCES chat_messages (message_id),
    FOREIGN KEY (created_by_user_id) REFERENCES users (user_id)
);
CREATE INDEX ix_carding_version_widget_id ON carding_version (widget_id);
CREATE UNIQUE INDEX ix_carding_version_widget_id_active_unique ON carding_version (widget_id) WHERE is_active = true;
