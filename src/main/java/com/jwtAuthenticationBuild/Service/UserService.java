package com.jwtAuthenticationBuild.Service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jwtAuthenticationBuild.DTO.UserResponseDto;
import com.jwtAuthenticationBuild.Entity.Role;
import com.jwtAuthenticationBuild.Entity.User;
import com.jwtAuthenticationBuild.Exception.ResourceNotFoundException;
import com.jwtAuthenticationBuild.Mapper.UserMapper;
import com.jwtAuthenticationBuild.Repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserService {

	private final UserRepository repo;
	private final UserMapper mapper;
	private final RefreshTokenService refreshTokens;

	public UserResponseDto getByUsername(String username) {
		return mapper.toUserResponseDto(repo.findByUsername(username)
				.orElseThrow(() -> new ResourceNotFoundException("User not found")));
	}

	public List<UserResponseDto> listAll() {
		return repo.findAll().stream().map(mapper::toUserResponseDto).toList();
	}

	/**
	 * Changes a user's role. The user's refresh tokens are deleted so they must log in again;
	 * their current access token already follows the new role because the filter reloads the user from the DB.
	 */
	@Transactional
	public UserResponseDto updateRole(Long id, Role role) {
		User user = repo.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("User not found with id " + id));
		user.setRole(role.name());
		repo.save(user);
		refreshTokens.deleteAllForUser(user);
		return mapper.toUserResponseDto(user);
	}
}
