package com.jwtAuthenticationBuild.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jwtAuthenticationBuild.Entity.RefreshToken;
import com.jwtAuthenticationBuild.Entity.User;
import com.jwtAuthenticationBuild.Exception.InvalidTokenException;
import com.jwtAuthenticationBuild.Repository.RefreshTokenRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Opaque, server-side refresh tokens with rotation and reuse detection.
 *
 * - The raw token is a random 256-bit value returned to the client once.
 * - Only its SHA-256 hash is stored, so a database leak does not leak usable tokens.
 * - Every refresh revokes the presented token and issues a new one in the same "family".
 * - Presenting an already-revoked token means it was stolen or replayed, so the whole family is revoked.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RefreshTokenService {

	private static final SecureRandom RANDOM = new SecureRandom();

	private final RefreshTokenRepository repository;

	@Value("${jwt.refresh-expiration-ms}")
	private long refreshExpirationMs;

	/** Result of a successful rotation. */
	public record Rotation(User user, String newRefreshToken) {
	}

	/** Called at login: starts a new token family and returns the raw refresh token. */
	@Transactional
	public String createForLogin(User user) {
		return issue(user, UUID.randomUUID().toString());
	}

	/**
	 * Validates the presented token, revokes it and issues its replacement.
	 * noRollbackFor: the revocations done before throwing must be committed.
	 */
	@Transactional(noRollbackFor = InvalidTokenException.class)
	public Rotation rotate(String rawToken) {
		RefreshToken stored = repository.findByTokenHash(hash(rawToken))
				.orElseThrow(() -> new InvalidTokenException("Invalid refresh token"));

		if (stored.isRevoked()) {
			// An old token was replayed: assume theft and kill every token in the chain.
			log.warn("Refresh token reuse detected, revoking token family {}", stored.getFamilyId());
			repository.revokeFamily(stored.getFamilyId());
			throw new InvalidTokenException("Refresh token reuse detected. Please log in again.");
		}

		if (stored.getExpiresAt().isBefore(Instant.now())) {
			stored.setRevoked(true);
			throw new InvalidTokenException("Refresh token expired. Please log in again.");
		}

		stored.setRevoked(true);
		User user = stored.getUser();
		Hibernate.initialize(user);

		return new Rotation(user, issue(user, stored.getFamilyId()));
	}

	/** Logout: revokes the presented token's whole family. Idempotent, unknown tokens are ignored. */
	@Transactional
	public void revoke(String rawToken) {
		repository.findByTokenHash(hash(rawToken))
				.ifPresent(token -> repository.revokeFamily(token.getFamilyId()));
	}

	/** Logout everywhere / forced re-login after a role change. */
	@Transactional
	public void revokeAllForUser(Long userId) {
		repository.revokeAllForUser(userId);
	}

	private String issue(User user, String familyId) {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

		Instant now = Instant.now();
		repository.save(RefreshToken.builder()
				.tokenHash(hash(rawToken))
				.user(user)
				.familyId(familyId)
				.createdAt(now)
				.expiresAt(now.plusMillis(refreshExpirationMs))
				.revoked(false)
				.build());

		return rawToken;
	}

	private static String hash(String rawToken) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 not available", e);
		}
	}
}
