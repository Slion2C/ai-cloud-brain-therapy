package com.cloudbrain.rbac.repository;

import com.cloudbrain.rbac.domain.RbacPermission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RbacPermissionRepository extends JpaRepository<RbacPermission, Long> {

    Optional<RbacPermission> findByPermissionCode(String permissionCode);

    List<RbacPermission> findByIdIn(Collection<Long> ids);
}
