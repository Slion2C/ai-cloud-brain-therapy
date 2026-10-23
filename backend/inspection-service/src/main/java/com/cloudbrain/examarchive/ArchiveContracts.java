package com.cloudbrain.examarchive;

import java.time.LocalDateTime;
import java.util.List;
import com.cloudbrain.common.examai.ExamAiContracts.Selection;
import com.cloudbrain.common.examai.ExamComparisonContracts.Change;
import com.cloudbrain.attachment.dto.AttachmentResponse;

public final class ArchiveContracts {
    private ArchiveContracts(){}
    public record Page<T>(List<T> items,long total,int page,int size){}
    public record PatientRow(Long id,String name,Integer age,String gender,String phone,long examCount,LocalDateTime latestDate){}
    public record Metadata(LocalDateTime acquiredAt,String dateSource,String region,String side,String view,String contrast,
                           String plane,String speed,String gain,String doppler,String coverage,String confirmedFindings,boolean confirmed,long revision){}
    public record ExamRow(Long id,Long patientId,String patientName,String orderNo,String profile,String itemName,String status,
                          LocalDateTime recordDate,Metadata metadata,String summary,String report,String adoptedAiText,
                          int attachmentCount,Long acceptedComparisonId,String thumbnailUrl){}
    public record Detail(ExamRow exam,List<AttachmentResponse> attachments){}
    public record Compatibility(String status,List<String> reasons,List<String> missing){}
    public record Candidate(ExamRow exam,List<String> reasons,Compatibility compatibility){}
    public record Pair(Selection previous,Selection current){}
    public record Start(Long previousOrderId,Long currentOrderId,List<Pair> pairs,boolean correspondenceConfirmed,
                        String commonScope,long previousRevision,long currentRevision){}
    public record Review(int version,List<Change> changes){}
    public record Version(int version){}
    public record TaskView(Long id,Long previousOrderId,Long currentOrderId,String status,String phase,int version,
                           Start input,List<Change> changes,String error,LocalDateTime createdAt,boolean editableCurrent){}
    public record Applied(Long taskId,int version,String text){}
}
