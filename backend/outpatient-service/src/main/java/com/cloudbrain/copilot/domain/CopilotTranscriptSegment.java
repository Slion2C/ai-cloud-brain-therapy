package com.cloudbrain.copilot.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name="copilot_transcript_segment")
public class CopilotTranscriptSegment {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="session_id", nullable=false) private Long sessionId;
    @Column(name="public_id", nullable=false, unique=true, length=100) private String publicId;
    @Column(name="sequence_no", nullable=false) private Integer sequenceNo;
    @Column(nullable=false, length=20) private String speaker;
    @Column(nullable=false, columnDefinition="TEXT") private String text;
    @Column(nullable=false, length=20) private String source;
    private Double confidence;
    @Column(name="start_ms") private Long startMs;
    @Column(name="end_ms") private Long endMs;
    @Column(nullable=false) private Boolean edited=false;
    @Column(name="created_at", nullable=false) private LocalDateTime createdAt=LocalDateTime.now();
    @Column(name="updated_at", nullable=false) private LocalDateTime updatedAt=LocalDateTime.now();
    protected CopilotTranscriptSegment() {}
    public CopilotTranscriptSegment(Long sessionId,String publicId,Integer sequenceNo,String speaker,String text,String source,Double confidence,Long startMs,Long endMs,Boolean edited){this.sessionId=sessionId;this.publicId=publicId;this.sequenceNo=sequenceNo;this.speaker=speaker;this.text=text;this.source=source;this.confidence=confidence;this.startMs=startMs;this.endMs=endMs;this.edited=edited==null?false:edited;}
    public String getPublicId(){return publicId;} public Long getSessionId(){return sessionId;} public Integer getSequenceNo(){return sequenceNo;} public String getSpeaker(){return speaker;} public String getText(){return text;} public String getSource(){return source;} public Double getConfidence(){return confidence;} public Long getStartMs(){return startMs;} public Long getEndMs(){return endMs;} public Boolean getEdited(){return edited;}
    public void edit(String text,String speaker){this.text=text;this.speaker=speaker;this.edited=true;this.updatedAt=LocalDateTime.now();}
}
