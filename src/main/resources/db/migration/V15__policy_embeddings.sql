-- AI 검색(의미 검색)용 정책 벡터. 정책당 한 행이고, 글(정책 공개 정보) 해시가 바뀐 정책만 다시 만든다
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE policy_embeddings (
    policy_id  BIGINT       PRIMARY KEY,
    text_hash  CHAR(64)     NOT NULL,
    model      VARCHAR(50)  NOT NULL,
    embedding  vector(1536) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_policy_embeddings_policy
        FOREIGN KEY (policy_id) REFERENCES policies (id) ON DELETE CASCADE
);
