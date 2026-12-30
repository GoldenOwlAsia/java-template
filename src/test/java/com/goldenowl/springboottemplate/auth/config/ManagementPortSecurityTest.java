package com.goldenowl.springboottemplate.auth.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.goldenowl.springboottemplate.app.constant.ProfileConstant;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Real servers on both ports: actuator is open on the internal port and absent from the API. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles(ProfileConstant.TEST)
class ManagementPortSecurityTest {

  private static final int MANAGEMENT_PORT = freePort();

  private final HttpClient http = HttpClient.newHttpClient();

  @LocalServerPort private int apiPort;

  @DynamicPropertySource
  static void managementPort(DynamicPropertyRegistry registry) {
    registry.add("management.server.port", () -> MANAGEMENT_PORT);
  }

  @Test
  void prometheus_isOpenOnManagementPort() throws Exception {
    HttpResponse<String> response = get(MANAGEMENT_PORT, "/actuator/prometheus");

    assertEquals(200, response.statusCode());
    assertTrue(response.body().contains("jvm_memory_used_bytes"));
  }

  @Test
  void health_isOpenOnManagementPort() throws Exception {
    assertEquals(200, get(MANAGEMENT_PORT, "/actuator/health").statusCode());
  }

  @Test
  void prometheus_isNotServedOnApiPort() throws Exception {
    assertEquals(401, get(apiPort, "/actuator/prometheus").statusCode());
  }

  private HttpResponse<String> get(int port, String path) throws Exception {
    return http.send(
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
        HttpResponse.BodyHandlers.ofString());
  }

  private static int freePort() {
    try (ServerSocket socket = new ServerSocket(0)) {
      return socket.getLocalPort();
    } catch (IOException ex) {
      throw new IllegalStateException(ex);
    }
  }
}
