package com.jwtAuthenticationBuild.Security;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.jwtAuthenticationBuild.Entity.User;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;

/**
 * Creates and validates short-lived JWT access tokens (HS256).
 * Refresh tokens are NOT JWTs - see RefreshTokenService.
 */
@Component
public class JwtUtil {

	@Value("${jwt.secret}")
	private String secret;

	@Value("${jwt.access-expiration-ms}")
	private long accessExpirationMs;

	private Key key;

	@PostConstruct
	void init() {
		// Fail fast on startup if the secret is missing or too weak (HS256 needs >= 256 bits).
		if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
			throw new IllegalStateException("jwt.secret (JWT_SECRET) must be at least 32 characters long");
		}
		this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
	}

	public long getAccessExpirationSeconds() {
		return accessExpirationMs / 1000;
	}

	public String generateToken(User user) {
		Date now = new Date();
		return Jwts.builder()
				.setSubject(user.getUsername())
				.claim("userId", user.getId())
				.claim("role", user.getRole())
				.setIssuedAt(now)
				.setExpiration(new Date(now.getTime() + accessExpirationMs))
				.signWith(key)
				.compact();
	}

	/** @return true only if the signature is valid and the token is not expired. */
	public boolean validateToken(String token) {
		try {
			parse(token);
			return true;
		} catch (JwtException | IllegalArgumentException e) {
			return false;
		}
	}

	public String extractUsername(String token) {
		return getClaims(token).getSubject();
	}

	public Claims getClaims(String token) {
		return parse(token);
	}

	private Claims parse(String token) {
		return Jwts.parserBuilder()
				.setSigningKey(key)
				.build()
				.parseClaimsJws(token)
				.getBody();
	}
}
