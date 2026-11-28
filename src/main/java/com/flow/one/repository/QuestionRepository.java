package com.flow.one.repository;

import static com.flow.one.jooq.rag.Tables.QUESTIONS;

import java.util.List;

import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import com.flow.one.dto.rag.QuestionDto;

import lombok.RequiredArgsConstructor;

/**
 * {@code rag.questions} 資料存取類別。
 */
@RequiredArgsConstructor
@Repository
public class QuestionRepository {

    private final DSLContext dsl;

    public List<QuestionDto> findQuestion(int limit) {
        return dsl.select(QUESTIONS.QUESTION)
                .from(QUESTIONS)
                .orderBy(QUESTIONS.QUESTION_ID)
                .limit(limit)
                .fetchInto(QuestionDto.class);
    }
}
