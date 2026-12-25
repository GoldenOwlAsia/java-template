package com.goldenowl.springboottemplate.article.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ArticleSaveDTO(
    // Matches GO_ARTICLE.title VARCHAR(255); longer would fail in the DB as a 409.
    @NotBlank(message = "Title can not be null or empty")
        @Size(max = 255, message = "Title must be at most 255 characters")
        String title,
    @NotBlank(message = "Content can not be null or empty")
        @Size(max = 100_000, message = "Content must be at most 100000 characters")
        String content) {}
