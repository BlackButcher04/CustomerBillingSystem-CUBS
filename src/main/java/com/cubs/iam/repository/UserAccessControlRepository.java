package com.cubs.iam.repository;

import com.cubs.core.security.ModuleCode;
import com.cubs.iam.domain.UserAccessControl;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserAccessControlRepository extends JpaRepository<UserAccessControl, Integer> {

    List<UserAccessControl> findByUserIdOrderByModuleAsc(Integer userId);

    Optional<UserAccessControl> findByUserIdAndModule(Integer userId, ModuleCode module);

    long countByUserId(Integer userId);

    void deleteByUserId(Integer userId);
}
