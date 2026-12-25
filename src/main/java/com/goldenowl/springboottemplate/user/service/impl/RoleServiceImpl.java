package com.goldenowl.springboottemplate.user.service.impl;

import com.goldenowl.springboottemplate.user.entity.RoleEntity;
import com.goldenowl.springboottemplate.user.enumeration.RoleName;
import com.goldenowl.springboottemplate.user.repository.RoleRepository;
import com.goldenowl.springboottemplate.user.service.RoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
class RoleServiceImpl implements RoleService {

  private final RoleRepository roleRepository;

  @Override
  public RoleEntity getRole(RoleName name) {
    // Flyway seeds every role: a missing one is a broken deployment (500), not a client's 404.
    return roleRepository
        .findByName(name.name())
        .orElseThrow(() -> new IllegalStateException("Role %s is not seeded".formatted(name)));
  }
}
