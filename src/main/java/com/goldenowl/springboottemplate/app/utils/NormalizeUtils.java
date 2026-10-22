package com.goldenowl.springboottemplate.app.utils;

import java.util.Locale;
import lombok.experimental.UtilityClass;

@UtilityClass
public class NormalizeUtils {

  /** Canonical form for case-insensitive identifiers (email, username keys). */
  public static String lowerTrim(String value) {
    return value == null ? null : value.trim().toLowerCase(Locale.ROOT);
  }
}
