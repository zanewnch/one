from __future__ import annotations

import argparse
import hashlib
import json
import subprocess
from pathlib import Path
from urllib.parse import quote

DATASET_URL = "https://rajpurkar.github.io/SQuAD-explorer/dataset/dev-v2.0.json"
LICENSE_URL = "https://creativecommons.org/licenses/by-sa/4.0/"
LICENSE = "CC BY-SA 4.0"


def sql_str(value: str) -> str:
    return "'" + value.replace("'", "''") + "'"


def build_sql(source: Path, force: bool) -> tuple[str, tuple[int, int, int, int]]:
    if not source.is_file():
        raise FileNotFoundError(f"Dataset file not found: {source}")

    raw = source.read_bytes()
    payload = json.loads(raw.decode("utf-8"))
    if payload.get("version") != "v2.0":
        raise ValueError(f"Expected SQuAD v2.0, got {payload.get('version')!r}")

    lines: list[str] = ["BEGIN;"]
    if force:
        lines.append(
            "TRUNCATE TABLE rag.answers, rag.questions, rag.chunks, rag.documents, rag.dataset_metadata RESTART IDENTITY;"
        )

    metadata = {
        "dataset": "Stanford Question Answering Dataset (SQuAD) v2.0",
        "split": "dev",
        "source_url": DATASET_URL,
        "source_sha256": hashlib.sha256(raw).hexdigest(),
        "license": LICENSE,
        "license_url": LICENSE_URL,
        "attribution": "Rajpurkar et al., Stanford Question Answering Dataset; source passages are Wikipedia articles",
        "transformation": "Each SQuAD paragraph is stored as one chunk; questions and answer spans remain linked to that chunk.",
    }
    meta_values = ",\n    ".join(f"({sql_str(k)}, {sql_str(v)})" for k, v in metadata.items())
    lines.append(f"INSERT INTO rag.dataset_metadata (key, value) VALUES\n    {meta_values};")

    doc_rows: list[str] = []
    chunk_rows: list[str] = []
    question_rows: list[str] = []
    answer_rows: list[str] = []

    for article_index, article in enumerate(payload["data"]):
        document_id = f"squad-v2-dev-{article_index:03d}"
        title = article["title"]
        source_url = "https://en.wikipedia.org/wiki/" + quote(title.replace(" ", "_"), safe="()_,")
        doc_rows.append(
            f"({sql_str(document_id)}, {sql_str(title)}, {sql_str(source_url)}, "
            f"{sql_str(metadata['attribution'])}, {sql_str(LICENSE)})"
        )

        for chunk_index, paragraph in enumerate(article["paragraphs"]):
            chunk_id = f"{document_id}-p{chunk_index:04d}"
            chunk_rows.append(
                f"({sql_str(chunk_id)}, {sql_str(document_id)}, {chunk_index}, {sql_str(paragraph['context'])})"
            )

            for item in paragraph["qas"]:
                is_answerable = not item["is_impossible"]
                question_rows.append(
                    f"({sql_str(item['id'])}, {sql_str(chunk_id)}, {sql_str(item['question'])}, "
                    f"{'TRUE' if is_answerable else 'FALSE'})"
                )
                if is_answerable:
                    for answer in item["answers"]:
                        answer_rows.append(
                            f"({sql_str(item['id'])}, {sql_str(answer['text'])}, {answer['answer_start']})"
                        )

    lines.append(
        "INSERT INTO rag.documents (document_id, title, source_url, attribution, license) VALUES\n    "
        + ",\n    ".join(doc_rows)
        + ";"
    )
    lines.append(
        "INSERT INTO rag.chunks (chunk_id, document_id, chunk_index, content) VALUES\n    "
        + ",\n    ".join(chunk_rows)
        + ";"
    )
    lines.append(
        "INSERT INTO rag.questions (question_id, chunk_id, question, is_answerable) VALUES\n    "
        + ",\n    ".join(question_rows)
        + ";"
    )
    lines.append(
        "INSERT INTO rag.answers (question_id, answer_text, answer_start) VALUES\n    "
        + ",\n    ".join(answer_rows)
        + ";"
    )
    lines.append("COMMIT;")

    counts = (len(doc_rows), len(chunk_rows), len(question_rows), len(answer_rows))
    return "\n".join(lines) + "\n", counts


def main() -> None:
    parser = argparse.ArgumentParser(
        description="Import the official SQuAD v2.0 dev split into the PostgreSQL container."
    )
    parser.add_argument("--source", type=Path, default=Path("data/source/squad-dev-v2.0.json"))
    parser.add_argument("--container", default="one-postgres")
    parser.add_argument("--user", default="one")
    parser.add_argument("--database", default="one")
    parser.add_argument("--force", action="store_true", help="Truncate existing tables before importing.")
    args = parser.parse_args()

    sql, counts = build_sql(args.source, args.force)
    cmd = [
        "wsl", "-e", "bash", "-lc",
        f"docker exec -i {args.container} psql -U {args.user} -d {args.database} -v ON_ERROR_STOP=1",
    ]
    subprocess.run(cmd, input=sql.encode("utf-8"), check=True)
    print(
        f"Imported {counts[0]} documents, {counts[1]} chunks, "
        f"{counts[2]} questions, {counts[3]} answers into PostgreSQL ({args.container}/{args.database})."
    )


if __name__ == "__main__":
    main()
