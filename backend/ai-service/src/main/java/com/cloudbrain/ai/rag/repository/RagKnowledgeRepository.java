package com.cloudbrain.ai.rag.repository;

import com.cloudbrain.ai.rag.domain.RagKnowledge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RagKnowledgeRepository extends JpaRepository<RagKnowledge, Long> {

    Optional<RagKnowledge> findFirstBySceneAndPrimaryKeywordOrderByPriorityDescIdAsc(String scene, String primaryKeyword);

    List<RagKnowledge> findBySceneAndEnabledTrue(String scene);

    Optional<RagKnowledge> findFirstBySceneAndDepartmentNameAndEnabledTrue(String scene, String departmentName);
}

