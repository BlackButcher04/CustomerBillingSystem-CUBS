package com.cubs.iam.access;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.AccessRight;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.iam.domain.AppUser;
import com.cubs.iam.domain.Role;
import com.cubs.iam.domain.UserStatus;
import com.cubs.iam.repository.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * CUBS_11: the two rules that decide what a user can actually do.
 */
@SpringBootTest
@Transactional
class AccessControlServiceTest {

    @Autowired private AccessControlService accessControl;
    @Autowired private PermissionService permissions;
    @Autowired private AppUserRepository users;
    @Autowired private com.cubs.iam.auth.PasswordHasher hasher;
    @Autowired private SessionContext session;
    @Autowired private Clock clock;

    @BeforeEach
    void signInAsAdmin() {
        session.clear();
        // The service records who changed the matrix, so a session is required.
        session.signIn(new com.cubs.core.security.SignedInUser(
                1, "admin", "System Administrator", "ADMIN",
                new EnumMap<>(Map.of(ModuleCode.ACCESS_CONTROL, AccessRight.ALL))));
    }

    @Test
    @DisplayName("The ADMIN role always keeps Access Control and Audit Trail, whatever is submitted")
    void adminKeepsTheTwoModulesItNeeds() {
        Map<ModuleCode, AccessRight> submitted = new EnumMap<>(ModuleCode.class);
        for (ModuleCode module : ModuleCode.values()) {
            submitted.put(module, AccessRight.NONE);
        }

        accessControl.saveRole(Role.ADMIN, submitted);

        Map<ModuleCode, AccessRight> resolved = permissions.roleRights(Role.ADMIN);
        assertThat(resolved.get(ModuleCode.ACCESS_CONTROL)).isEqualTo(AccessRight.ALL);
        assertThat(resolved.get(ModuleCode.AUDIT_TRAIL)).isEqualTo(AccessRight.ALL);
    }

    @Test
    @DisplayName("E-1: Add without View is rejected")
    void rejectsRightWithoutView() {
        Map<ModuleCode, AccessRight> submitted = new EnumMap<>(ModuleCode.class);
        submitted.put(ModuleCode.CUSTOMER, new AccessRight(false, true, false, false));

        assertThatThrownBy(() -> accessControl.saveRole(Role.USER, submitted))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.ACCESS_CONTROL_INVALID);
    }

    @Test
    @DisplayName("A module with no rights at all means no access, and is allowed")
    void allowsModuleWithoutAccess() {
        Map<ModuleCode, AccessRight> submitted = new EnumMap<>(ModuleCode.class);
        submitted.put(ModuleCode.CUSTOMER, AccessRight.VIEW);
        submitted.put(ModuleCode.QUOTATION, AccessRight.NONE);

        accessControl.saveRole(Role.USER, submitted);

        Map<ModuleCode, AccessRight> resolved = permissions.roleRights(Role.USER);
        assertThat(resolved.get(ModuleCode.CUSTOMER).canView()).isTrue();
        assertThat(resolved.get(ModuleCode.QUOTATION).hasAny()).isFalse();
    }

    @Test
    @DisplayName("A per-user override cannot exceed the role (CUBS_11 rule)")
    void userOverrideIsClampedToTheRole() {
        AppUser user = createUser();

        // The USER role is not given delete rights on Customer by the V2 seed.
        Map<ModuleCode, AccessRight> override = new EnumMap<>(ModuleCode.class);
        override.put(ModuleCode.CUSTOMER, AccessRight.ALL);
        accessControl.saveUserOverrides(user.getUserId(), override);

        AccessRight effective = permissions.effectiveRights(Role.USER, user.getUserId())
                .get(ModuleCode.CUSTOMER);
        AccessRight roleRight = permissions.roleRights(Role.USER).get(ModuleCode.CUSTOMER);

        assertThat(effective.canAdd()).isEqualTo(roleRight.canAdd());
        assertThat(effective.canDelete()).isEqualTo(roleRight.canDelete());
        assertThat(effective.hasAny()).isTrue();
    }

    @Test
    @DisplayName("An override can narrow the role")
    void userOverrideCanNarrowTheRole() {
        AppUser user = createUser();

        Map<ModuleCode, AccessRight> override = new EnumMap<>(ModuleCode.class);
        override.put(ModuleCode.PAYMENT, AccessRight.VIEW);
        accessControl.saveUserOverrides(user.getUserId(), override);

        AccessRight effective = permissions.effectiveRights(Role.USER, user.getUserId())
                .get(ModuleCode.PAYMENT);

        assertThat(effective.canView()).isTrue();
        assertThat(effective.canAdd()).isFalse();
        assertThat(effective.canEdit()).isFalse();
        assertThat(effective.canDelete()).isFalse();
    }

    @Test
    @DisplayName("Reset removes every override so the role applies again")
    void resetRemovesOverrides() {
        AppUser user = createUser();
        Map<ModuleCode, AccessRight> override = new EnumMap<>(ModuleCode.class);
        override.put(ModuleCode.PAYMENT, AccessRight.VIEW);
        accessControl.saveUserOverrides(user.getUserId(), override);

        accessControl.resetUserOverrides(user.getUserId());

        assertThat(permissions.hasOverrides(user.getUserId())).isFalse();
        assertThat(permissions.effectiveRights(Role.USER, user.getUserId()))
                .isEqualTo(permissions.roleRights(Role.USER));
    }

    @Test
    @DisplayName("Every module is present in the matrix, even with no rights")
    void matrixCoversEveryModule() {
        assertThat(accessControl.roleMatrix(Role.USER)).hasSize(ModuleCode.values().length);
    }

    private AppUser createUser() {
        AppUser user = new AppUser();
        user.setUsername("t-" + UUID.randomUUID().toString().substring(0, 12));
        user.setFullName("Access Test");
        user.setEmail(user.getUsername() + "@cubs.test");
        user.setRole(Role.USER);
        user.setStatus(UserStatus.ACTIVE);
        user.setPasswordHash(hasher.hash("Secret@123"));
        user.setCreatedAt(LocalDateTime.now(clock));
        return users.saveAndFlush(user);
    }
}
