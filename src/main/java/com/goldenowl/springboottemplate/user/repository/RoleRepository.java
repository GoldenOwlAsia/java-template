package com.goldenowl.springboottemplate.user.repository;

import com.goldenowl.springboottemplate.user.entity.RoleEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleRepository extends JpaRepository<RoleEntity, String> {

  Optional<RoleEntity> findByName(String name);
}
