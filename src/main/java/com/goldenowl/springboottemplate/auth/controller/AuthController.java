package com.goldenowl.springboottemplate.auth.controller;

import com.goldenowl.springboottemplate.app.exception.InvalidTokenException;
import com.goldenowl.springboottemplate.auth.dto.LoginRequestDTO;
import com.goldenowl.springboottemplate.auth.dto.LoginResponseDTO;
import com.goldenowl.springboottemplate.auth.dto.OAuth2CodeDTO;
import com.goldenowl.springboottemplate.auth.dto.RefreshTokenDTO;
import com.goldenowl.springboottemplate.auth.dto.RegistrationDTO;
import com.goldenowl.springboottemplate.auth.dto.TokenResponseDTO;
import com.goldenowl.springboottemplate.auth.dto.VerificationTokenDTO;
import com.goldenowl.springboottemplate.auth.service.AuthService;
import com.goldenowl.springboottemplate.auth.utils.BearerTokenUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth")
class AuthController {

  private final AuthService authService;

  @PostMapping("/login")
  LoginResponseDTO login(
      @Valid @RequestBody LoginRequestDTO loginRequestDTO, HttpServletRequest request) {
    return authService.login(loginRequestDTO, request.getRemoteAddr());
  }

  @PostMapping("/logout")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void logout(
      @Valid @RequestBody RefreshTokenDTO refreshTokenDTO,
      @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader) {
    String accessToken =
        BearerTokenUtils.fromAuthorizationHeader(authHeader)
            .orElseThrow(() -> new InvalidTokenException("Authorization Bearer token is required"));
    authService.logout(accessToken, refreshTokenDTO.refreshToken());
  }

  @PostMapping("/refresh-token")
  TokenResponseDTO refreshToken(@Valid @RequestBody RefreshTokenDTO refreshTokenDTO) {
    return authService.refreshToken(refreshTokenDTO.refreshToken());
  }

  @PostMapping("/oauth2/token")
  LoginResponseDTO exchangeOAuth2Code(@Valid @RequestBody OAuth2CodeDTO oauth2CodeDTO) {
    return authService.exchangeOAuth2Code(oauth2CodeDTO.code());
  }

  @PostMapping("/sign-up")
  @ResponseStatus(HttpStatus.CREATED)
  void signUp(@Valid @RequestBody RegistrationDTO registrationDTO, HttpServletRequest request) {
    authService.signup(registrationDTO, request.getRemoteAddr());
  }

  @PostMapping("/verification")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void verifyUser(@Valid @RequestBody VerificationTokenDTO verificationTokenDTO) {
    authService.verifyUserRegistration(verificationTokenDTO.token());
  }

  @PostMapping("/refresh-user-verification")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void refreshUserVerification(
      @RequestParam("username")
          @NotBlank(message = "Username must not be blank")
          @Pattern(regexp = RegistrationDTO.USERNAME_REGEX, message = "Username is not valid")
          String username,
      HttpServletRequest request) {
    authService.refreshUserVerification(username, request.getRemoteAddr());
  }
}
