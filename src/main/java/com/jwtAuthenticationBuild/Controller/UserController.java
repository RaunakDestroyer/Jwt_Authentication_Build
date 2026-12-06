package com.jwtAuthenticationBuild.Controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jwtAuthenticationBuild.DTO.UserResponseDto;
import com.jwtAuthenticationBuild.Service.UserService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserController {

	private final UserService service;

	/** Any authenticated user (USER or ADMIN). */
	@GetMapping("/me")
	public ResponseEntity<UserResponseDto> me(Authentication authentication) {
		return ResponseEntity.ok(service.getByUsername(authentication.getName()));
	}
}
