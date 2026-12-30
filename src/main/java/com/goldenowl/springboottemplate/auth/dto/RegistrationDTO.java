package com.goldenowl.springboottemplate.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegistrationDTO(
    @NotEmpty(message = "Username can not be null or empty")
        @Pattern(regexp = RegistrationDTO.USERNAME_REGEX, message = "Username is not valid")
        String username,
    @NotEmpty(message = "Password can not be null or empty")
        @Pattern(
            // Any printable ASCII, so password managers work; 64 chars fit BCrypt's 72 bytes.
            regexp = "^(?=.*[A-Za-z])(?=.*\\d)[\\x20-\\x7E]{8,64}$",
            message = "Password must be 8-64 chars and include at least one letter and one digit")
        String password,
    @NotEmpty(message = "Name of user can not be null or empty")
        @Size(max = 255, message = "Name must be at most 255 characters")
        String name,
    @NotEmpty(message = "Email can not be null or empty")
        @Size(max = 254, message = "Email must be at most 254 characters")
        @Email(regexp = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", message = "Email is not valid")
        String email) {

  /** Shared with endpoints that take a username of a self-registered account. */
  public static final String USERNAME_REGEX = "^[a-z0-9][a-z0-9_]{3,15}$";
}
