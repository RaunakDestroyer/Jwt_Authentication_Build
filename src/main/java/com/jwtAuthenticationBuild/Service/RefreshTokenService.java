package com.jwtAuthenticationBuild.Service;

import java.time.Instant;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jwtAuthenticationBuild.Entity.RefreshToken;
import com.jwtAuthenticationBuild.Entity.User;
import com.jwtAuthenticationBuild.Exception.InvalidTokenException;
import com.jwtAuthenticationBuild.Repository.RefreshTokenRepository;

import lombok.RequiredArgsConstructor;

/**
 * Simple refresh tokens:
 * - created at login (random UUID + expiry date, saved in the DB),
 * - checked when the client asks for a new access token,
 * - deleted at logout.
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

	private final RefreshTokenRepository repository;

	@Value("${jwt.refresh-expiration-ms}")
	private long refreshExpirationMs;

	/** Creates and saves a new refresh token for the user. */
	public RefreshToken createRefreshToken(User user) {
		RefreshToken refreshToken = RefreshToken.builder()
				.token(UUID.randomUUID().toString())
				.expiryDate(Instant.now().plusMillis(refreshExpirationMs))
				.user(user)
				.build();
		return repository.save(refreshToken);
	}

	/** Finds the token in the DB, or throws 401 if it does not exist. */
	public RefreshToken findByToken(String token) {
		return repository.findByToken(token)
				.orElseThrow(() -> new InvalidTokenException("Invalid refresh token"));
	}

	/** Returns the token if it is still valid; deletes it and throws 401 if it has expired. */
	public RefreshToken verifyExpiration(RefreshToken token) {
		if (token.getExpiryDate().isBefore(Instant.now())) {
			repository.delete(token);
			throw new InvalidTokenException("Refresh token expired, please log in again");
		}
		return token;
	}

	/** Logout: deletes this one token. Unknown tokens are ignored. */
	@Transactional
	public void deleteToken(String token) {
		repository.findByToken(token).ifPresent(repository::delete);
	}

	/** Logout from all devices, or forced re-login after a role change. */
	@Transactional
	public void deleteAllForUser(User user) {
		repository.deleteByUser(user);
	}
}
