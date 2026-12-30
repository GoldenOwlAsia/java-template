package com.goldenowl.springboottemplate.user.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import com.goldenowl.springboottemplate.user.entity.RoleEntity;
import com.goldenowl.springboottemplate.user.enumeration.RoleName;
import com.goldenowl.springboottemplate.user.repository.RoleRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RoleServiceImplTest {

  @Mock private RoleRepository roleRepository;

  @InjectMocks private RoleServiceImpl roleService;

  @Test
  void getRole_returnsRole() {
    RoleEntity role = new RoleEntity();
    role.setName("ADMIN");
    when(roleRepository.findByName("ADMIN")).thenReturn(Optional.of(role));

    assertEquals(role, roleService.getRole(RoleName.ADMIN));
  }

  @Test
  void getRole_throwsWhenMissing() {
    when(roleRepository.findByName("USER")).thenReturn(Optional.empty());

    assertThrows(IllegalStateException.class, () -> roleService.getRole(RoleName.USER));
  }
}
