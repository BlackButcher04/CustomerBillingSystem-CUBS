package com.cubs.repository;

import com.cubs.domain.security.Role;
import com.cubs.domain.security.RoleAccessControl;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RoleAccessControlRepository extends JpaRepository<RoleAccessControl, Integer> {

    List<RoleAccessControl> findByRole(Role role);
}
