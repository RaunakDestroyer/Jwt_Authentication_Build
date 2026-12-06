package com.jwtAuthenticationBuild.Controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jwtAuthenticationBuild.DTO.UpdateRoleRequest;
import com.jwtAuthenticationBuild.DTO.UserResponseDto;
import com.jwtAuthenticationBuild.Service.UserService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Every endpoint in this controller requires the ADMIN role (403 for everyone else). */
@RestController
@RequestMapping("/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminController {

	private final UserService service;

	@GetMapping("/users")
	public ResponseEntity<List<UserResponseDto>> listUsers() {
		return ResponseEntity.ok(service.listAll());
	}

	@PutMapping("/users/{id}/role")
	public ResponseEntity<UserResponseDto> updateRole(@PathVariable Long id,
			@Valid @RequestBody UpdateRoleRequest request) {
		return ResponseEntity.ok(service.updateRole(id, request.getRole()));
	}
}
