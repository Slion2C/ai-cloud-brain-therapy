package com.cloudbrain.rbac.repository;

import com.cloudbrain.rbac.domain.RbacRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RbacRoleRepository extends JpaRepository<RbacRole, Long> {

    Optional<RbacRole> findByRoleCode(String roleCode);

    List<RbacRole> findByIdIn(Collection<Long> ids);
}
