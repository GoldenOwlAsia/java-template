package com.goldenowl.springboottemplate.app.dto;

import java.util.Map;
import lombok.Builder;

/**
 * Body of every error response. {@code requestId} matches the {@code X-Request-Id} header and the
 * server logs, so clients can quote it in bug reports.
 */
@Builder
public record ErrorResponseDTO(
    int status, String message, String path, String requestId, Map<String, String> errors) {}
