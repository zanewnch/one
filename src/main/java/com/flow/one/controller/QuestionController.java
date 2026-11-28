package com.flow.one.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.flow.one.dto.ApiResponse;
import com.flow.one.dto.rag.QuestionDto;
import com.flow.one.service.QuestionService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/questions")
public class QuestionController {

  private final QuestionService questionService;

  @GetMapping
  public ResponseEntity<ApiResponse<List<QuestionDto>>> question() {
    return ResponseEntity.ok(ApiResponse.ok(questionService.findQuestion()));
  }
}
