package com.goldenowl.springboottemplate.article.dto;

import java.time.LocalDateTime;

public record ArticleDetailDTO(
    String id, String title, String content, LocalDateTime createdAt, ArticleAuthorDTO author) {}
