package com.cubs.iam.repository;

import com.cubs.core.security.ModuleCode;
import com.cubs.iam.domain.Role;
import com.cubs.iam.domain.RoleAccessControl;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RoleAccessControlRepository extends JpaRepository<RoleAccessControl, Integer> {

    List<RoleAccessControl> findByRoleOrderByModuleAsc(Role role);

    Optional<RoleAccessControl> findByRoleAndModule(Role role, ModuleCode module);
}
