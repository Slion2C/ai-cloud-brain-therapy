package com.cloudbrain.copilot.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name="copilot_draft")
public class CopilotDraft {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="public_id",nullable=false,unique=true,length=100) private String publicId;
    @Column(name="session_id",nullable=false) private Long sessionId;
    @Column(nullable=false) private Long version;
    @Column(nullable=false,length=20) private String status;
    @Column(name="sections_json",nullable=false,columnDefinition="TEXT") private String sectionsJson;
    @Column(name="missing_fields_json",columnDefinition="TEXT") private String missingFieldsJson;
    @Column(name="source_refs_json",columnDefinition="TEXT") private String sourceRefsJson;
    @Column(name="model_used",nullable=false) private Boolean modelUsed=false;
    @Column(name="mock_used",nullable=false) private Boolean mockUsed=false;
    @Column(name="error_message",length=500) private String errorMessage;
    @Column(name="generated_at",nullable=false) private LocalDateTime generatedAt=LocalDateTime.now();
    @Column(name="confirmed_at") private LocalDateTime confirmedAt;
    protected CopilotDraft() {}
    public CopilotDraft(String publicId,Long sessionId,Long version,String status,String sectionsJson,String missingFieldsJson,String sourceRefsJson,Boolean modelUsed,Boolean mockUsed,String errorMessage){this.publicId=publicId;this.sessionId=sessionId;this.version=version;this.status=status;this.sectionsJson=sectionsJson;this.missingFieldsJson=missingFieldsJson;this.sourceRefsJson=sourceRefsJson;this.modelUsed=modelUsed;this.mockUsed=mockUsed;this.errorMessage=errorMessage;}
    public String getPublicId(){return publicId;} public Long getSessionId(){return sessionId;} public Long getVersion(){return version;} public String getStatus(){return status;} public String getSectionsJson(){return sectionsJson;} public String getMissingFieldsJson(){return missingFieldsJson;} public String getSourceRefsJson(){return sourceRefsJson;} public Boolean getModelUsed(){return modelUsed;} public Boolean getMockUsed(){return mockUsed;} public String getErrorMessage(){return errorMessage;} public LocalDateTime getGeneratedAt(){return generatedAt;} public LocalDateTime getConfirmedAt(){return confirmedAt;}
    public void confirm(){status="CONFIRMED";confirmedAt=LocalDateTime.now();}
    public void edit(String sections,String missing){status="EDITED";sectionsJson=sections;missingFieldsJson=missing;}
}
