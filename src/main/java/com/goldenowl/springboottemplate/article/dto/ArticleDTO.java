package com.goldenowl.springboottemplate.article.dto;

import java.time.LocalDateTime;

public record ArticleDTO(String id, String title, LocalDateTime createdAt, String username) {}
