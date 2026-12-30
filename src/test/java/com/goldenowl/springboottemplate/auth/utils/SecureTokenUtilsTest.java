package com.goldenowl.springboottemplate.auth.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SecureTokenUtilsTest {

  @Test
  void sha256Hex_matchesKnownVector() {
    // FIPS 180-2 test vector; Postgres encode(sha256('abc'), 'hex') returns the same.
    assertEquals(
        "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
        SecureTokenUtils.sha256Hex("abc"));
  }

  @Test
  void newToken_isUrlSafe256BitsAndUnique() {
    String token = SecureTokenUtils.newToken();

    assertTrue(token.matches("[A-Za-z0-9_-]{43}"), token);
    assertNotEquals(token, SecureTokenUtils.newToken());
  }
}
