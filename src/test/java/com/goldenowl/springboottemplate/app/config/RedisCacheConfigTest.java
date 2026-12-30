package com.goldenowl.springboottemplate.app.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.goldenowl.springboottemplate.article.dto.ArticleAuthorDTO;
import com.goldenowl.springboottemplate.article.dto.ArticleDetailDTO;
import java.nio.ByteBuffer;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

class RedisCacheConfigTest {

  @Test
  void cachedRecordDtoRoundTrips() {
    @SuppressWarnings("unchecked")
    SerializationPair<Object> values =
        (SerializationPair<Object>)
            new RedisCacheConfig().redisCacheConfiguration().getValueSerializationPair();
    ArticleDetailDTO article =
        new ArticleDetailDTO(
            "id-1",
            "Title",
            "Body",
            LocalDateTime.of(2026, 1, 1, 9, 30),
            new ArticleAuthorDTO("alice", "Alice"));

    ByteBuffer stored = values.write(article);

    assertEquals(article, values.read(stored));
  }
}
