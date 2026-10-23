package com.cloudbrain.ai.rag.repository;

import com.cloudbrain.ai.rag.domain.RagChunk;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;

import java.util.List;
import java.util.Optional;

public interface RagChunkRepository extends JpaRepository<RagChunk, Long> {

    @org.springframework.data.jpa.repository.Query("select c from RagChunk c join fetch c.document d where d.scene = :scene")
    List<RagChunk> findBySceneWithDocument(@org.springframework.data.repository.query.Param("scene") String scene);

    boolean existsByDocument_IdAndScene(Long documentId, String scene);

    Optional<RagChunk> findByDocument_IdAndScene(Long documentId, String scene);

    List<RagChunk> findByDocument_IdOrderByChunkIndexAscIdAsc(Long documentId);

    @Modifying
    void deleteByDocument_Id(Long documentId);
}
