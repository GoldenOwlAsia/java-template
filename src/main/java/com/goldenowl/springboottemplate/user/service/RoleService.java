package com.goldenowl.springboottemplate.user.service;

import com.goldenowl.springboottemplate.user.entity.RoleEntity;
import com.goldenowl.springboottemplate.user.enumeration.RoleName;

public interface RoleService {

  RoleEntity getRole(RoleName name);
}
