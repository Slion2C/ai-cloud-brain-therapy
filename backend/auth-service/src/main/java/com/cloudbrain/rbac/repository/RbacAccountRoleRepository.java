package com.cloudbrain.rbac.repository;

import com.cloudbrain.rbac.domain.RbacAccountRole;
import com.cloudbrain.rbac.domain.RbacAccountRoleId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface RbacAccountRoleRepository extends JpaRepository<RbacAccountRole, RbacAccountRoleId> {

    List<RbacAccountRole> findByAccountTypeAndAccountId(String accountType, Long accountId);

    List<RbacAccountRole> findByAccountTypeAndAccountIdIn(String accountType, Collection<Long> accountIds);

    void deleteByAccountTypeAndAccountId(String accountType, Long accountId);
}
