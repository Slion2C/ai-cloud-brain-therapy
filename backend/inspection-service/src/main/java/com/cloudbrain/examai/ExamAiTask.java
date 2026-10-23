package com.cloudbrain.examai;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "exam_ai_task")
public class ExamAiTask {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable=false) private Long orderId;
    @Column(nullable=false) private Long doctorId;
    @Column(nullable=false, length=16) private String kind;
    @Column(nullable=false, length=32) private String profile;
    @Column(nullable=false, length=24) private String status = "PENDING";
    private Long parentId;
    @Column(nullable=false) private int confirmedVersion;
    @Column(nullable=false, length=64) private String sourceHash;
    @Column(nullable=false, columnDefinition="LONGTEXT") private String selectionsJson;
    @Column(nullable=false, length=2000) private String scopeText;
    @Column(nullable=false, columnDefinition="TEXT") private String clinicalContext;
    @Column(columnDefinition="LONGTEXT") private String resultJson;
    @Column(columnDefinition="LONGTEXT") private String confirmedJson;
    @Column(nullable=false,columnDefinition="LONGTEXT") private String reviewHistoryJson="[]";
    public String getReviewHistoryJson(){ return reviewHistoryJson; }
    public void reviewHistory(String json){ this.reviewHistoryJson=json; }
    private Long confirmedBy;
    private LocalDateTime confirmedAt;
    private Long adoptedBy;
    private LocalDateTime adoptedAt;
    @Column(length=1000) private String errorMessage;
    @Column(nullable=false) private LocalDateTime createdAt = LocalDateTime.now();
    @Column(nullable=false) private LocalDateTime updatedAt = LocalDateTime.now();
    @Version private long rowVersion;
    protected ExamAiTask() {}
    public ExamAiTask(Long orderId, Long doctorId, String kind, String profile, Long parentId,
                      int version, String hash, String selections, String scope, String context) {
        this.orderId=orderId; this.doctorId=doctorId; this.kind=kind; this.profile=profile; this.parentId=parentId;
        this.confirmedVersion=version; this.sourceHash=hash; this.selectionsJson=selections; this.scopeText=scope; this.clinicalContext=context;
    }
    public void state(String state) { this.status=state; this.updatedAt=LocalDateTime.now(); }
    public void succeed(String result) { this.resultJson=result; state("SUCCEEDED"); }
    public void fail(String error) { this.errorMessage=error == null ? "处理失败，可重试或手工填写" : error.substring(0, Math.min(error.length(),1000)); state("FAILED"); }
    public void confirm(String json,Long doctorId) { this.confirmedJson=json; this.confirmedVersion++; this.confirmedBy=doctorId; this.confirmedAt=LocalDateTime.now(); this.updatedAt=LocalDateTime.now(); }
    public void adopt(Long doctorId) { this.adoptedBy=doctorId; this.adoptedAt=LocalDateTime.now(); state("ADOPTED"); }
    public void unconfirm() { this.confirmedJson=null; this.confirmedVersion++; this.updatedAt=LocalDateTime.now(); }
    public Long getId(){return id;} public Long getOrderId(){return orderId;} public Long getDoctorId(){return doctorId;}
    public String getKind(){return kind;} public String getProfile(){return profile;} public String getStatus(){return status;}
    public Long getParentId(){return parentId;} public int getConfirmedVersion(){return confirmedVersion;}
    public String getSourceHash(){return sourceHash;} public String getSelectionsJson(){return selectionsJson;}
    public String getScopeText(){return scopeText;} public String getClinicalContext(){return clinicalContext;}
    public String getResultJson(){return resultJson;} public String getConfirmedJson(){return confirmedJson;}
    public String getErrorMessage(){return errorMessage;} public LocalDateTime getCreatedAt(){return createdAt;}
    public LocalDateTime getUpdatedAt(){return updatedAt;}
}
