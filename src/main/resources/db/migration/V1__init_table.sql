CREATE TABLE dataset_metadata (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL
);

CREATE TABLE documents (
    document_id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    source_url TEXT NOT NULL,
    attribution TEXT NOT NULL,
    license TEXT NOT NULL
);

CREATE TABLE chunks (
    chunk_id TEXT PRIMARY KEY,
    document_id TEXT NOT NULL,
    chunk_index INTEGER NOT NULL,
    content TEXT NOT NULL,
    UNIQUE (document_id, chunk_index),
    CONSTRAINT fk_chunks_document
        FOREIGN KEY (document_id) REFERENCES documents(document_id)
);

CREATE TABLE questions (
    question_id TEXT PRIMARY KEY,
    chunk_id TEXT NOT NULL,
    question TEXT NOT NULL,
    is_answerable BOOLEAN NOT NULL,
    CONSTRAINT fk_questions_chunk
        FOREIGN KEY (chunk_id) REFERENCES chunks(chunk_id)
);

CREATE TABLE answers (
    answer_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    question_id TEXT NOT NULL,
    answer_text TEXT NOT NULL,
    answer_start INTEGER NOT NULL,
    CONSTRAINT fk_answers_question
        FOREIGN KEY (question_id) REFERENCES questions(question_id)
);

CREATE INDEX idx_chunks_document_id ON chunks(document_id);
CREATE INDEX idx_questions_chunk_id ON questions(chunk_id);
CREATE INDEX idx_questions_answerable ON questions(is_answerable);
