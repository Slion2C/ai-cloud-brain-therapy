package com.cloudbrain.copilot.repository;
import com.cloudbrain.copilot.domain.CopilotTranscriptSegment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface CopilotTranscriptRepository extends JpaRepository<CopilotTranscriptSegment,Long> { List<CopilotTranscriptSegment> findBySessionIdOrderBySequenceNoAsc(Long sessionId); long countBySessionId(Long sessionId); java.util.Optional<CopilotTranscriptSegment> findByPublicId(String publicId); }
