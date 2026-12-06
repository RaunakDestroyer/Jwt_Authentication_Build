package com.jwtAuthenticationBuild.DTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class LoginResponse {

	private String accessToken;
	private String refreshToken;
	private String tokenType;
	/** Access token lifetime in seconds. */
	private long expiresIn;
	private String username;
	private String role;
	private String message;
}
