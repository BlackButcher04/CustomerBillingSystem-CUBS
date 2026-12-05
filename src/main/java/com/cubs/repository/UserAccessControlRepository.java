package com.cubs.repository;

import com.cubs.domain.security.UserAccessControl;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UserAccessControlRepository extends JpaRepository<UserAccessControl, Integer> {

    List<UserAccessControl> findByUserId(Integer userId);
}
