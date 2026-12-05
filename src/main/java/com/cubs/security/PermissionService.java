package com.cubs.security;

import com.cubs.domain.security.AccessRight;
import com.cubs.domain.security.AppUser;
import com.cubs.domain.security.ModuleCode;
import com.cubs.domain.security.Role;
import com.cubs.domain.security.RoleAccessControl;
import com.cubs.domain.security.UserAccessControl;
import com.cubs.repository.RoleAccessControlRepository;
import com.cubs.repository.UserAccessControlRepository;
import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

@Service
public class PermissionService {

    private final RoleAccessControlRepository roleAccess;
    private final UserAccessControlRepository userAccess;

    public PermissionService(RoleAccessControlRepository roleAccess,
                             UserAccessControlRepository userAccess) {
        this.roleAccess = roleAccess;
        this.userAccess = userAccess;
    }

    public Map<ModuleCode, EnumSet<AccessRight>> loadFor(AppUser user) {
        Map<ModuleCode, EnumSet<AccessRight>> effective = new EnumMap<>(ModuleCode.class);

        List<RoleAccessControl> roleRows = roleAccess.findByRole(user.getRole());
        for (RoleAccessControl row : roleRows) {
            effective.put(row.getModuleCode(), rightsOf(row));
        }

        List<UserAccessControl> overrides = userAccess.findByUserId(user.getUserId());
        for (UserAccessControl override : overrides) {
            EnumSet<AccessRight> roleRights = effective.getOrDefault(
                    override.getModuleCode(), EnumSet.noneOf(AccessRight.class));
            EnumSet<AccessRight> userRights = rightsOf(override);
            userRights.retainAll(roleRights);

            // The specification requires every module to keep at least View.
            if (userRights.isEmpty() && roleRights.contains(AccessRight.VIEW)) {
                userRights.add(AccessRight.VIEW);
            }
            effective.put(override.getModuleCode(), userRights);
        }

        // The ADMIN role must always be able to reach Access Control and Audit Trail.
        if (user.getRole() == Role.ADMIN) {
            effective.computeIfAbsent(ModuleCode.ACCESS_CONTROL, m -> EnumSet.noneOf(AccessRight.class))
                    .add(AccessRight.VIEW);
            effective.computeIfAbsent(ModuleCode.AUDIT_TRAIL, m -> EnumSet.noneOf(AccessRight.class))
                    .add(AccessRight.VIEW);
        }

        return effective;
    }

    private EnumSet<AccessRight> rightsOf(RoleAccessControl row) {
        EnumSet<AccessRight> rights = EnumSet.noneOf(AccessRight.class);
        if (row.isCanView()) {
            rights.add(AccessRight.VIEW);
        }
        if (row.isCanAdd()) {
            rights.add(AccessRight.ADD);
        }
        if (row.isCanEdit()) {
            rights.add(AccessRight.EDIT);
        }
        if (row.isCanDelete()) {
            rights.add(AccessRight.DELETE);
        }
        return rights;
    }

    private EnumSet<AccessRight> rightsOf(UserAccessControl row) {
        EnumSet<AccessRight> rights = EnumSet.noneOf(AccessRight.class);
        if (row.isCanView()) {
            rights.add(AccessRight.VIEW);
        }
        if (row.isCanAdd()) {
            rights.add(AccessRight.ADD);
        }
        if (row.isCanEdit()) {
            rights.add(AccessRight.EDIT);
        }
        if (row.isCanDelete()) {
            rights.add(AccessRight.DELETE);
        }
        return rights;
    }
}
