package com.jwtAuthenticationBuild.Entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A refresh token saved in the database.
 * One row is created per login, so a user logged in on two devices has two rows.
 */
@Entity
@Table(name = "refresh_tokens")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RefreshToken {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** The token value sent to the client (a random UUID). */
	@Column(nullable = false, unique = true)
	private String token;

	/** After this time the token can no longer be used. */
	@Column(nullable = false)
	private Instant expiryDate;

	@ManyToOne
	@JoinColumn(name = "user_id", nullable = false)
	private User user;
}
