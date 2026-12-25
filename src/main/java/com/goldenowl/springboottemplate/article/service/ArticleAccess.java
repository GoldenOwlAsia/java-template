package com.goldenowl.springboottemplate.article.service;

import com.goldenowl.springboottemplate.article.repository.ArticleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ownership checks for {@code @PreAuthorize}, e.g. {@code @articleAccess.isAuthor(#id,
 * authentication.name)}. Unknown ids return false, so non-admins get 403 rather than learning which
 * ids exist.
 */
@Component("articleAccess")
@RequiredArgsConstructor
public class ArticleAccess {

  private final ArticleRepository articleRepository;

  @Transactional(readOnly = true)
  public boolean isAuthor(String articleId, String username) {
    return articleRepository.existsByIdAndAuthorUsername(articleId, username);
  }
}
