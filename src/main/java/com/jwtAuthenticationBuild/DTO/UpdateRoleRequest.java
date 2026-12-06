package com.jwtAuthenticationBuild.DTO;

import com.jwtAuthenticationBuild.Entity.Role;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UpdateRoleRequest {

	@NotNull(message = "role is required (USER or ADMIN)")
	private Role role;
}
