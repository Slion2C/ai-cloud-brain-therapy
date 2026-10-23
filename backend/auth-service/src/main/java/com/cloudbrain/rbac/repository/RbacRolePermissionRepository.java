package com.cloudbrain.rbac.repository;

import com.cloudbrain.rbac.domain.RbacRolePermission;
import com.cloudbrain.rbac.domain.RbacRolePermissionId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface RbacRolePermissionRepository extends JpaRepository<RbacRolePermission, RbacRolePermissionId> {

    List<RbacRolePermission> findByRoleId(Long roleId);

    List<RbacRolePermission> findByRoleIdIn(Collection<Long> roleIds);

    void deleteByRoleId(Long roleId);
}
