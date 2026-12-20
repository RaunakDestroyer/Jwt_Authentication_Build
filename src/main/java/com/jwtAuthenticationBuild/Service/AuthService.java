package com.jwtAuthenticationBuild.Service;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.jwtAuthenticationBuild.DTO.LoginRequest;
import com.jwtAuthenticationBuild.DTO.LoginResponse;
import com.jwtAuthenticationBuild.DTO.RegisterRequest;
import com.jwtAuthenticationBuild.DTO.RegisterResponseDto;
import com.jwtAuthenticationBuild.DTO.UserResponseDto;
import com.jwtAuthenticationBuild.Entity.RefreshToken;
import com.jwtAuthenticationBuild.Entity.Role;
import com.jwtAuthenticationBuild.Entity.User;
import com.jwtAuthenticationBuild.Exception.InvalidTokenException;
import com.jwtAuthenticationBuild.Exception.ResourceNotFoundException;
import com.jwtAuthenticationBuild.Exception.UsernameAlreadyExistsException;
import com.jwtAuthenticationBuild.Mapper.UserMapper;
import com.jwtAuthenticationBuild.Repository.UserRepository;
import com.jwtAuthenticationBuild.Security.JwtUtil;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuthService {

	private static final String BEARER_PREFIX = "Bearer ";

	private final UserRepository repo;
	private final PasswordEncoder encoder;
	private final AuthenticationManager manager;
	private final JwtUtil jwt;
	private final UserMapper mapper;
	private final RefreshTokenService refreshTokens;

	public RegisterResponseDto register(RegisterRequest request) {

		if (repo.existsByUsername(request.getUsername())) {
			throw new UsernameAlreadyExistsException("Username already exists. Try with something else.");
		}

		User user = User.builder()
				.username(request.getUsername())
				.password(encoder.encode(request.getPassword()))
				.email(request.getEmail())
				.role(Role.USER.name()) // never trust a client-supplied role
				.build();

		repo.save(user);

		RegisterResponseDto response = mapper.toRegisterResponseDto(user);
		response.setMessage("User created successfully!");

		return response;
	}

	public LoginResponse login(LoginRequest req) {

		// Throws BadCredentialsException (-> 401) on a wrong username or password.
		manager.authenticate(new UsernamePasswordAuthenticationToken(req.getUsername(), req.getPassword()));

		User user = repo.findByUsername(req.getUsername())
				.orElseThrow(() -> new ResourceNotFoundException("User not found"));

		RefreshToken refreshToken = refreshTokens.createRefreshToken(user);
		return buildResponse(user, refreshToken.getToken(), "Login successful");
	}

	/** Checks the refresh token and returns a new access token. The same refresh token is returned. */
	public LoginResponse refresh(String token) {
		RefreshToken refreshToken = refreshTokens.verifyExpiration(refreshTokens.findByToken(token));
		return buildResponse(refreshToken.getUser(), refreshToken.getToken(), "Token refreshed");
	}

	public void logout(String refreshToken) {
		refreshTokens.deleteToken(refreshToken);
	}

	public void logoutAll(String username) {
		User user = repo.findByUsername(username)
				.orElseThrow(() -> new ResourceNotFoundException("User not found"));
		refreshTokens.deleteAllForUser(user);
	}

	public UserResponseDto validate(String authorizationHeader) {

		if (authorizationHeader == null || !authorizationHeader.startsWith(BEARER_PREFIX)) {
			throw new InvalidTokenException("Missing or malformed Authorization header");
		}

		String token = authorizationHeader.substring(BEARER_PREFIX.length()).trim();

		if (!jwt.validateToken(token)) {
			throw new InvalidTokenException("Invalid or expired token");
		}

		User user = repo.findByUsername(jwt.extractUsername(token))
				.orElseThrow(() -> new InvalidTokenException("Token belongs to a user that no longer exists"));

		return mapper.toUserResponseDto(user);
	}

	private LoginResponse buildResponse(User user, String refreshToken, String message) {
		return new LoginResponse(
				jwt.generateToken(user),
				refreshToken,
				"Bearer",
				jwt.getAccessExpirationSeconds(),
				user.getUsername(),
				user.getRole(),
				message);
	}
}
