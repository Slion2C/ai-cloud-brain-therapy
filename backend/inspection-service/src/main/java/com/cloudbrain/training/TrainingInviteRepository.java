package com.cloudbrain.training;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TrainingInviteRepository extends JpaRepository<TrainingInvite, Long> {
    boolean existsByCodeHash(String codeHash);
    List<TrainingInvite> findAllByOrderByIdDesc();
}
