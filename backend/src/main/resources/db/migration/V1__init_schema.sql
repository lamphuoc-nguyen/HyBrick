create database MicroOs;

CREATE TABLE projects (
                          id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                          name                VARCHAR(120) NOT NULL,
                          slug                VARCHAR(120) NOT NULL UNIQUE,
                          source_type         VARCHAR(24)  NOT NULL, -- DOCKER_IMAGE | GIT_REPO | SOURCE_UPLOAD
                          image_or_repo_url   TEXT         NOT NULL,
                          branch              VARCHAR(120) NOT NULL DEFAULT 'main',
                          build_mode          VARCHAR(24)  NOT NULL DEFAULT 'AUTO_DETECT', -- DOCKERFILE | AUTO_DETECT | IMAGE_ONLY
                          dockerfile_path     VARCHAR(255) NOT NULL DEFAULT 'Dockerfile',
                          start_command       TEXT,
                          detected_stack      VARCHAR(64),
                          container_port      INTEGER      NOT NULL DEFAULT 8080,
                          host_port           INTEGER      UNIQUE,
                          memory_limit_mb     INTEGER      NOT NULL DEFAULT 512,
                          cpu_limit           NUMERIC(4,2) NOT NULL DEFAULT 1.00,
                          keep_versions       INTEGER      NOT NULL DEFAULT 1,
                          status              VARCHAR(24)  NOT NULL DEFAULT 'CREATED', -- CREATED | BUILDING | DEPLOYING | RUNNING | STOPPED | FAILED
                          active_container_id VARCHAR(128),
                          created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
                          updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

                          CONSTRAINT chk_source_type CHECK (source_type IN ('DOCKER_IMAGE', 'GIT_REPO', 'SOURCE_UPLOAD')),
                          CONSTRAINT chk_build_mode CHECK (build_mode IN ('DOCKERFILE', 'AUTO_DETECT', 'IMAGE_ONLY')),
                          CONSTRAINT chk_project_status CHECK (status IN ('CREATED', 'BUILDING', 'DEPLOYING', 'RUNNING', 'STOPPED', 'FAILED')),
                          CONSTRAINT chk_ports CHECK (container_port BETWEEN 1 AND 65535 AND (host_port IS NULL OR host_port BETWEEN 1024 AND 65535)),
                          CONSTRAINT chk_resources CHECK (memory_limit_mb >= 64 AND cpu_limit > 0 AND keep_versions >= 0)
);

CREATE INDEX idx_projects_status ON projects(status);

CREATE TABLE env_variables (
                               id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                               project_id      UUID         NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
                               var_key         VARCHAR(255) NOT NULL,
                               var_value_enc   TEXT         NOT NULL, -- Mã hóa AES-256 ở tầng ứng dụng
                               is_secret       BOOLEAN      NOT NULL DEFAULT FALSE,
                               created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
                               updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

                               CONSTRAINT uq_project_env_key UNIQUE (project_id, var_key)
);

CREATE INDEX idx_env_vars_project ON env_variables(project_id);

CREATE TABLE deployments (
                             id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                             project_id      UUID         NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
                             version_tag     VARCHAR(64)  NOT NULL,
                             detected_stack  VARCHAR(64),
                             image_tag       VARCHAR(255),
                             image_id        VARCHAR(128),
                             container_id    VARCHAR(128),
                             assigned_port   INTEGER,
                             status          VARCHAR(32)  NOT NULL DEFAULT 'QUEUED',
    -- QUEUED | CLONING | PACKAGING_AND_BUILDING | STARTING | HEALTH_CHECKING | RUNNING | FAILED | CANCELLED
                             build_log_path  TEXT,
                             error_summary   TEXT,
                             raw_error_log   TEXT,
                             started_at      TIMESTAMPTZ,
                             finished_at     TIMESTAMPTZ,
                             created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_deployments_project_created ON deployments(project_id, created_at DESC);
CREATE INDEX idx_deployments_status ON deployments(status);

CREATE TABLE tunnel_sessions (
                                 id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                 project_id      UUID         NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
                                 provider        VARCHAR(32)  NOT NULL DEFAULT 'CLOUDFLARED', -- CLOUDFLARED | RELAY
                                 target_port     INTEGER      NOT NULL,
                                 public_url      TEXT,
                                 guard_enabled   BOOLEAN      NOT NULL DEFAULT FALSE,
                                 access_token    VARCHAR(255),
                                 expires_at      TIMESTAMPTZ,
                                 status          VARCHAR(24)  NOT NULL DEFAULT 'OFFLINE', -- CONNECTED | RECONNECTING | EXPIRED | STOPPED | OFFLINE
                                 process_ref     VARCHAR(255),
                                 created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
                                 updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

                                 CONSTRAINT chk_tunnel_status CHECK (status IN ('CONNECTED', 'RECONNECTING', 'EXPIRED', 'STOPPED', 'OFFLINE'))
);

CREATE INDEX idx_tunnel_expires ON tunnel_sessions(expires_at) WHERE status = 'CONNECTED';
CREATE INDEX idx_tunnel_project ON tunnel_sessions(project_id);

CREATE TABLE cleanup_policies (
                                  id                      SMALLINT PRIMARY KEY DEFAULT 1,
                                  keep_images_per_project INTEGER  NOT NULL DEFAULT 1,
                                  prune_dangling_images   BOOLEAN  NOT NULL DEFAULT TRUE,
                                  prune_build_cache       BOOLEAN  NOT NULL DEFAULT TRUE,
                                  max_cache_age_hours     INTEGER  NOT NULL DEFAULT 48,
                                  cleanup_interval_mins   INTEGER  NOT NULL DEFAULT 60,
                                  updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE cleanup_runs (
                              id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                              trigger_type        VARCHAR(24) NOT NULL, -- SCHEDULED | MANUAL | POST_DEPLOY
                              status              VARCHAR(24) NOT NULL, -- RUNNING | COMPLETED | FAILED
                              temp_dirs_removed   INTEGER     NOT NULL DEFAULT 0,
                              images_removed      INTEGER     NOT NULL DEFAULT 0,
                              cache_reclaimed_mb  BIGINT      NOT NULL DEFAULT 0,
                              images_reclaimed_mb BIGINT      NOT NULL DEFAULT 0,
                              notes               TEXT,
                              started_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                              finished_at         TIMESTAMPTZ
);

CREATE INDEX idx_cleanup_runs_started ON cleanup_runs(started_at DESC);
