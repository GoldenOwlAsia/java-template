package com.goldenowl.springboottemplate.article.controller;

import com.goldenowl.springboottemplate.app.utils.PageableUtils;
import com.goldenowl.springboottemplate.article.dto.ArticleDTO;
import com.goldenowl.springboottemplate.article.dto.ArticleDetailDTO;
import com.goldenowl.springboottemplate.article.dto.ArticleSaveDTO;
import com.goldenowl.springboottemplate.article.service.ArticleService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/articles")
class ArticleController {

  private static final List<String> SORTABLE_FIELDS = List.of("createdAt", "title");

  /** Permission alone is not enough to change an article: the caller must own it (or be admin). */
  private static final String AUTHOR_OR_ADMIN =
      "(hasRole('ADMIN') or @articleAccess.isAuthor(#id, authentication.name))";

  private final ArticleService articleService;

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasAuthority('ARTICLE_CREATE')")
  ResponseEntity<Void> createArticle(
      @Valid @RequestBody ArticleSaveDTO articleSaveDTO, Authentication authentication) {
    String savedId = articleService.createArticle(authentication.getName(), articleSaveDTO);
    return ResponseEntity.created(URI.create("/api/v1/articles/" + savedId)).build();
  }

  @PutMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize("hasAuthority('ARTICLE_UPDATE') and " + AUTHOR_OR_ADMIN)
  void updateArticle(@PathVariable String id, @Valid @RequestBody ArticleSaveDTO articleSaveDTO) {
    articleService.updateArticle(id, articleSaveDTO);
  }

  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize("hasAuthority('ARTICLE_DELETE') and " + AUTHOR_OR_ADMIN)
  void deleteArticle(@PathVariable String id) {
    articleService.deleteArticle(id);
  }

  @GetMapping("/{id}")
  @PreAuthorize("hasAuthority('ARTICLE_READ')")
  ArticleDetailDTO getArticleDetailById(@PathVariable String id) {
    return articleService.getArticleDetailById(id);
  }

  @GetMapping
  @PreAuthorize("hasAuthority('ARTICLE_READ')")
  Page<ArticleDTO> getArticles(
      @PageableDefault(page = 0, size = 10, sort = "createdAt", direction = Sort.Direction.DESC)
          Pageable pageable) {
    PageableUtils.requireSortableBy(pageable, SORTABLE_FIELDS);
    return articleService.getArticles(pageable);
  }
}
