package com.cloudbrain.training;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** One invite per pilot session. Only the SHA-256 of the code is stored; auth-service consumes it at registration. */
@Entity
@Table(name = "training_invite")
public class TrainingInvite {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable=false, length=64, unique=true) private String codeHash;
    /** Plain code so a teacher can show the registration link again. Null for invites created before this column. */
    @Column(name="share_code", length=16) private String shareCode;
    @Column(nullable=false, length=64) private String label;
    @Column(nullable=false) private int maxUses;
    @Column(nullable=false) private int usedCount;
    @Column(nullable=false) private LocalDateTime expiresAt;
    @Column(nullable=false) private Boolean enabled=true;
    public static final String DOCTOR="DOCTOR", ADMIN="ADMIN";
    @Column(nullable=false) private Long createdBy;
    /** DOCTOR: created_by is a doctor_account id; ADMIN: an admin_account id. */
    @Column(nullable=false, length=16) private String creatorType=DOCTOR;
    @Column(nullable=false) private LocalDateTime createdAt=LocalDateTime.now();
    protected TrainingInvite() {}
    public TrainingInvite(String codeHash,String label,int maxUses,LocalDateTime expiresAt,Long createdBy,String creatorType) {
        this.codeHash=codeHash; this.label=label; this.maxUses=maxUses; this.expiresAt=expiresAt; this.createdBy=createdBy; this.creatorType=creatorType;
    }
    public void rememberCode(String codeHash, String shareCode) {
        this.codeHash = codeHash;
        this.shareCode = shareCode;
    }
    public String getShareCode() { return shareCode; }
    public void edit(String label,Integer maxUses,LocalDateTime expiresAt,Boolean enabled) {
        if(label!=null) this.label=label;
        if(maxUses!=null) this.maxUses=maxUses;
        if(expiresAt!=null) this.expiresAt=expiresAt;
        if(enabled!=null) this.enabled=enabled;
    }
    public Long getId(){return id;}
    public String getLabel(){return label;}
    public int getMaxUses(){return maxUses;}
    public int getUsedCount(){return usedCount;}
    public LocalDateTime getExpiresAt(){return expiresAt;}
    public Boolean getEnabled(){return enabled;}
    public LocalDateTime getCreatedAt(){return createdAt;}
    public Long getCreatedBy(){return createdBy;}
    public String getCreatorType(){return creatorType;}
}
