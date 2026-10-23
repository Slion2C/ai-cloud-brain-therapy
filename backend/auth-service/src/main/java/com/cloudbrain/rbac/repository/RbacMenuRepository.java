package com.cloudbrain.rbac.repository;

import com.cloudbrain.rbac.domain.RbacMenu;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RbacMenuRepository extends JpaRepository<RbacMenu, Long> {

    Optional<RbacMenu> findByMenuCodeAndAppCode(String menuCode, String appCode);

    List<RbacMenu> findByIdIn(Collection<Long> ids);
}
