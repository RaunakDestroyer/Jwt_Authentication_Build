package com.jwtAuthenticationBuild.Repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.jwtAuthenticationBuild.Entity.RefreshToken;
import com.jwtAuthenticationBuild.Entity.User;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

	Optional<RefreshToken> findByToken(String token);

	/** Deletes every refresh token of the user (logout from all devices). */
	void deleteByUser(User user);
}
