package com.cloudbrain.rbac.repository;

import com.cloudbrain.rbac.domain.RbacRoleMenu;
import com.cloudbrain.rbac.domain.RbacRoleMenuId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface RbacRoleMenuRepository extends JpaRepository<RbacRoleMenu, RbacRoleMenuId> {

    List<RbacRoleMenu> findByRoleId(Long roleId);

    List<RbacRoleMenu> findByRoleIdIn(Collection<Long> roleIds);

    void deleteByRoleId(Long roleId);
}
