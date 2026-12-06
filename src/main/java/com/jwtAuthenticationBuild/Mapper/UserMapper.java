package com.jwtAuthenticationBuild.Mapper;

import org.mapstruct.Mapper;

import com.jwtAuthenticationBuild.DTO.RegisterResponseDto;
import com.jwtAuthenticationBuild.DTO.UserResponseDto;
import com.jwtAuthenticationBuild.Entity.User;

@Mapper(componentModel = "spring")
public interface UserMapper {

	RegisterResponseDto toRegisterResponseDto(User request);

	UserResponseDto toUserResponseDto(User user);
}
