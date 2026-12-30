package com.goldenowl.springboottemplate.article.mapper;

import com.goldenowl.springboottemplate.article.dto.ArticleDTO;
import com.goldenowl.springboottemplate.article.dto.ArticleDetailDTO;
import com.goldenowl.springboottemplate.article.dto.ArticleSaveDTO;
import com.goldenowl.springboottemplate.article.entity.ArticleEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper
public interface ArticleMapper {

  ArticleDetailDTO mapToArticleDetailDTO(ArticleEntity articleEntity);

  @Mapping(target = "username", source = "author.username")
  ArticleDTO mapToDto(ArticleEntity entity);

  // Author is set by the service from the authenticated user, never from the request body.
  @Mapping(target = "author", ignore = true)
  ArticleEntity mapToEntity(ArticleSaveDTO dto);

  @Mapping(target = "id", ignore = true)
  @Mapping(target = "author", ignore = true)
  void mapToEntity(ArticleSaveDTO dto, @MappingTarget ArticleEntity articleEntity);
}
