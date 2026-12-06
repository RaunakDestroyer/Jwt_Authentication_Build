package com.jwtAuthenticationBuild.DTO;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Note: there is intentionally NO role field. Every self-registered user is a USER;
 * only an ADMIN can promote someone (PUT /admin/users/{id}/role).
 */
@Data
public class RegisterRequest {

	@NotBlank(message = "username is required")
	@Size(min = 3, max = 50, message = "username must be 3-50 characters")
	private String username;

	// BCrypt only uses the first 72 bytes, so cap the length.
	@NotBlank(message = "password is required")
	@Size(min = 8, max = 72, message = "password must be 8-72 characters")
	private String password;

	@NotBlank(message = "email is required")
	@Email(message = "email must be a valid address")
	private String email;
}
