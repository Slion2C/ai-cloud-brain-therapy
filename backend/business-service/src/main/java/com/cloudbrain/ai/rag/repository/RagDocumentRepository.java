package com.cloudbrain.ai.rag.repository;

import com.cloudbrain.ai.rag.domain.RagDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RagDocumentRepository extends JpaRepository<RagDocument, Long> {

    boolean existsByTitle(String title);

    Optional<RagDocument> findByTitle(String title);

    List<RagDocument> findAllByOrderByCreatedAtDescIdDesc();
}
