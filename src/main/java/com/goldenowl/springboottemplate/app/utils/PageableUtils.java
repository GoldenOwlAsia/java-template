package com.goldenowl.springboottemplate.app.utils;

import com.goldenowl.springboottemplate.app.exception.InvalidRequestException;
import java.util.List;
import lombok.experimental.UtilityClass;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@UtilityClass
public class PageableUtils {

  /**
   * Rejects {@code ?sort=} on anything but {@code allowed}. Without this a client can sort by any
   * entity path (e.g. {@code author.password}) and infer hidden values from the order.
   */
  public static void requireSortableBy(Pageable pageable, List<String> allowed) {
    for (Sort.Order order : pageable.getSort()) {
      if (!allowed.contains(order.getProperty())) {
        throw new InvalidRequestException(
            "Cannot sort by '%s'. Allowed: %s".formatted(order.getProperty(), allowed));
      }
    }
  }
}
