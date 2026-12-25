package com.goldenowl.springboottemplate.article.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goldenowl.springboottemplate.app.config.TestSecurityConfig;
import com.goldenowl.springboottemplate.app.constant.ProfileConstant;
import com.goldenowl.springboottemplate.app.exception.GlobalExceptionHandler;
import com.goldenowl.springboottemplate.article.dto.ArticleDTO;
import com.goldenowl.springboottemplate.article.dto.ArticleDetailDTO;
import com.goldenowl.springboottemplate.article.dto.ArticleSaveDTO;
import com.goldenowl.springboottemplate.article.service.ArticleAccess;
import com.goldenowl.springboottemplate.article.service.ArticleService;
import com.goldenowl.springboottemplate.auth.service.TokenBlacklistService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

@WebMvcTest(ArticleController.class)
@ActiveProfiles(ProfileConstant.TEST)
@Import({TestSecurityConfig.class, GlobalExceptionHandler.class})
class ArticleControllerTest {

  @Autowired private MockMvc mockMvc;

  @MockitoBean private ArticleService articleService;

  @MockitoBean(name = "articleAccess")
  private ArticleAccess articleAccess;

  // JwtBlacklistFilter is a Filter bean, so the MVC slice loads it.
  @MockitoBean private TokenBlacklistService tokenBlacklistService;

  @Autowired private JsonMapper jsonMapper;

  private static final String BASE_URL = "/api/v1/articles";

  private ArticleSaveDTO articleSaveDTO;

  private ArticleDetailDTO articleDetailDTO;

  private ArticleDTO articleDTO;

  private Page<ArticleDTO> articleDTOPage;

  private static final String ARTICLE_ID = "article-id-123";

  @BeforeEach
  void setup() {
    articleSaveDTO = new ArticleSaveDTO("Test Article", "Valid article content");
    articleDetailDTO = new ArticleDetailDTO(ARTICLE_ID, "Test Article Detail", "Body", null, null);
    articleDTO = new ArticleDTO(ARTICLE_ID, "Test Article", null, "author");

    articleDTOPage = new PageImpl<>(List.of(articleDTO));
  }

  @Test
  @WithMockUser(
      username = "alice",
      authorities = {"ARTICLE_CREATE"})
  void createArticle_shouldReturnCreatedStatusAndLocationHeader() throws Exception {
    when(articleService.createArticle(eq("alice"), any(ArticleSaveDTO.class)))
        .thenReturn(ARTICLE_ID);

    mockMvc
        .perform(
            post(BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(articleSaveDTO)))
        .andExpect(status().isCreated())
        .andExpect(header().string("Location", BASE_URL + "/" + ARTICLE_ID));

    verify(articleService).createArticle(eq("alice"), any(ArticleSaveDTO.class));
  }

  @Test
  @WithMockUser(
      username = "alice",
      authorities = {"ARTICLE_UPDATE"})
  void updateArticle_shouldReturnNoContent() throws Exception {
    when(articleAccess.isAuthor(ARTICLE_ID, "alice")).thenReturn(true);
    doNothing().when(articleService).updateArticle(eq(ARTICLE_ID), any(ArticleSaveDTO.class));

    mockMvc
        .perform(
            put(BASE_URL + "/" + ARTICLE_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(articleSaveDTO)))
        .andExpect(status().isNoContent());

    verify(articleService).updateArticle(eq(ARTICLE_ID), any(ArticleSaveDTO.class));
  }

  @Test
  @WithMockUser(authorities = {"ARTICLE_UPDATE"})
  void updateArticle_withInvalidDTO_shouldReturnBadRequest() throws Exception {
    ArticleSaveDTO invalidDTO = new ArticleSaveDTO(null, null);

    mockMvc
        .perform(
            put(BASE_URL + "/" + ARTICLE_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(invalidDTO)))
        .andExpect(status().isBadRequest());
  }

  @Test
  @WithMockUser(authorities = {"ARTICLE_UPDATE"})
  void updateArticle_withTitleOver255_shouldReturnBadRequest() throws Exception {
    ArticleSaveDTO dto = new ArticleSaveDTO("t".repeat(256), "content");

    mockMvc
        .perform(
            put(BASE_URL + "/" + ARTICLE_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(dto)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.title").value("Title must be at most 255 characters"));
  }

  @Test
  @WithMockUser(authorities = {"ARTICLE_CREATE"})
  void createArticle_withOversizedContent_shouldReturnBadRequest() throws Exception {
    ArticleSaveDTO dto = new ArticleSaveDTO("title", "c".repeat(100_001));

    mockMvc
        .perform(
            post(BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(dto)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.content").exists());
  }

  @Test
  @WithMockUser(
      username = "bob",
      authorities = {"ARTICLE_UPDATE"})
  void updateArticle_byNonAuthor_shouldReturnForbidden() throws Exception {
    when(articleAccess.isAuthor(ARTICLE_ID, "bob")).thenReturn(false);

    mockMvc
        .perform(
            put(BASE_URL + "/" + ARTICLE_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(articleSaveDTO)))
        .andExpect(status().isForbidden());

    verifyNoInteractions(articleService);
  }

  @Test
  @WithMockUser(
      username = "alice",
      authorities = {"ARTICLE_DELETE"})
  void deleteArticle_shouldReturnNoContent() throws Exception {
    when(articleAccess.isAuthor(ARTICLE_ID, "alice")).thenReturn(true);
    doNothing().when(articleService).deleteArticle(ARTICLE_ID);

    mockMvc.perform(delete(BASE_URL + "/" + ARTICLE_ID)).andExpect(status().isNoContent());

    verify(articleService).deleteArticle(ARTICLE_ID);
  }

  @Test
  @WithMockUser(
      username = "bob",
      authorities = {"ARTICLE_DELETE"})
  void deleteArticle_byNonAuthor_shouldReturnForbidden() throws Exception {
    mockMvc.perform(delete(BASE_URL + "/" + ARTICLE_ID)).andExpect(status().isForbidden());

    verifyNoInteractions(articleService);
  }

  @Test
  @WithMockUser(
      username = "admin",
      authorities = {"ROLE_ADMIN", "ARTICLE_DELETE"})
  void deleteArticle_byAdminNonAuthor_shouldReturnNoContent() throws Exception {
    mockMvc.perform(delete(BASE_URL + "/" + ARTICLE_ID)).andExpect(status().isNoContent());

    verify(articleService).deleteArticle(ARTICLE_ID);
  }

  @Test
  @WithMockUser
  void getArticleDetailById_withoutAuthority_shouldReturnForbidden() throws Exception {
    mockMvc.perform(get(BASE_URL + "/" + ARTICLE_ID)).andExpect(status().isForbidden());
  }

  @Test
  @WithMockUser(authorities = {"ARTICLE_READ"})
  void getArticleDetailById_shouldReturnArticleDetail() throws Exception {
    when(articleService.getArticleDetailById(ARTICLE_ID)).thenReturn(articleDetailDTO);

    mockMvc
        .perform(get(BASE_URL + "/" + ARTICLE_ID))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.title").value(articleDetailDTO.title()));

    verify(articleService).getArticleDetailById(ARTICLE_ID);
  }

  @Test
  @WithMockUser(authorities = {"ARTICLE_READ"})
  void getArticles_shouldReturnPagedArticles() throws Exception {
    when(articleService.getArticles(any(Pageable.class))).thenReturn(articleDTOPage);

    mockMvc
        .perform(get(BASE_URL).param("page", "0").param("size", "10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].title").value(articleDTO.title()));

    verify(articleService).getArticles(any(Pageable.class));
  }

  @Test
  @WithMockUser(authorities = {"ARTICLE_READ"})
  void getArticles_rejectsSortOnUnlistedField() throws Exception {
    mockMvc
        .perform(get(BASE_URL).param("sort", "author.password"))
        .andExpect(status().isBadRequest());
  }

  @Test
  @WithMockUser(authorities = {"ARTICLE_READ"})
  void getArticles_returnsPageMetadataBlock() throws Exception {
    when(articleService.getArticles(any())).thenReturn(Page.empty());

    mockMvc
        .perform(get(BASE_URL).param("sort", "title,asc"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.page.totalElements").value(0));
  }
}
