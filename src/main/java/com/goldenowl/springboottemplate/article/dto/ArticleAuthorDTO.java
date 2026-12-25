package com.goldenowl.springboottemplate.article.dto;

/** Public author fields only: every ARTICLE_READ holder sees this, so no email or roles. */
public record ArticleAuthorDTO(String username, String name) {}
