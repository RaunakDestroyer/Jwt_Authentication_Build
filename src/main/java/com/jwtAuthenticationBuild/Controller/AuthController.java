package com.jwtAuthenticationBuild.Controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jwtAuthenticationBuild.DTO.LoginRequest;
import com.jwtAuthenticationBuild.DTO.LoginResponse;
import com.jwtAuthenticationBuild.DTO.RefreshTokenRequest;
import com.jwtAuthenticationBuild.DTO.RegisterRequest;
import com.jwtAuthenticationBuild.DTO.RegisterResponseDto;
import com.jwtAuthenticationBuild.DTO.UserResponseDto;
import com.jwtAuthenticationBuild.Service.AuthService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

	private final AuthService service;

	@PostMapping("/register")
	public ResponseEntity<RegisterResponseDto> registerUser(@Valid @RequestBody RegisterRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(service.register(request));
	}

	@PostMapping("/login")
	public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
		return ResponseEntity.ok(service.login(request));
	}

	@PostMapping("/refresh")
	public ResponseEntity<LoginResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
		return ResponseEntity.ok(service.refresh(request.getRefreshToken()));
	}

	/** Revokes the refresh token (and its whole rotation chain). Always 204, so it is safe to retry. */
	@PostMapping("/logout")
	public ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
		service.logout(request.getRefreshToken());
		return ResponseEntity.noContent().build();
	}

	/** Requires a valid access token. Revokes every refresh token of the caller (all devices). */
	@PostMapping("/logout-all")
	public ResponseEntity<Void> logoutAll(Authentication authentication) {
		service.logoutAll(authentication.getName());
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/validate")
	public ResponseEntity<UserResponseDto> validate(
			@RequestHeader(value = "Authorization", required = false) String header) {
		return ResponseEntity.ok(service.validate(header));
	}

}
