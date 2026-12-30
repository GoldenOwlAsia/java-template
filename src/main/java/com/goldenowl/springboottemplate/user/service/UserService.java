package com.goldenowl.springboottemplate.user.service;

import com.goldenowl.springboottemplate.user.dto.UserProfileDTO;
import com.goldenowl.springboottemplate.user.entity.UserEntity;
import java.util.Optional;

public interface UserService {

  UserProfileDTO getProfileByUsername(String username);

  UserEntity getUserByUsername(String username);

  /** Active user with roles and permissions loaded, or empty. */
  Optional<UserEntity> findActiveUser(String username);

  void deleteUser(String username);
}
