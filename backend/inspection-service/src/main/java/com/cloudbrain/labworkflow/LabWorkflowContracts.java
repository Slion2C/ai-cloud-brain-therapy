package com.cloudbrain.labworkflow;
import com.cloudbrain.common.lab.LabContracts.*;
import com.cloudbrain.common.examai.ExamAiContracts.Selection;
import com.cloudbrain.laborder.dto.LabDoctorOrderDetailResponse;
import com.cloudbrain.labresult.dto.LabResultResponse;
import java.time.LocalDateTime;
import java.util.*;
public final class LabWorkflowContracts {
    public record Page<T>(List<T> items,long total,int page,int size){}
    public record Workbench(Page<LabDoctorOrderDetailResponse> orders,Map<String,Long> counts){}
    public record Save(int version,Data data){}
    public record Version(int version){}
    public record Upload(String originalName,String mimeType,long sizeBytes){}
    public record Attachment(Long id,String originalName,String mimeType,long sizeBytes){}
    public record SignedUpload(Long attachmentId,String uploadUrl){}
    public record Workspace(int version,boolean confirmed,Data data){}
    public record Detail(LabDoctorOrderDetailResponse order,String profile,Workspace workspace,List<Attachment> attachments,LabResultResponse result,Long acceptedDraftId,Long acceptedComparisonId){}
    public record Start(String kind,int version,List<Selection> selections,Long previousOrderId,List<String> codes,boolean correspondenceConfirmed){}
    public record TaskView(Long id,Long orderId,Long previousOrderId,String kind,String status,String phase,int version,Object result,String error,LocalDateTime createdAt,Start input,long elapsedSeconds){}
    public record Review(int version,List<Change> changes){}
    public record Applied(Long taskId,int version,String text,Report report){}
    public record Complete(int version,Long acceptedDraftId,Integer draftVersion,Long acceptedComparisonId,Integer comparisonVersion){}
    public record PatientRow(Long id,String name,Integer age,String gender,String phone,long count){}
    public record ArchiveRow(Long orderId,Long resultId,String orderNo,Long itemId,String profile,String itemName,LocalDateTime recordDate,Data data,String summary,String interpretation,boolean structured,String comparisonMode){}
    public record Candidate(ArchiveRow exam,List<String> reasons){}
    public record PairView(Detail previous,Detail current,List<Difference> differences){}
    public record TrendPoint(Long orderId,String orderNo,LocalDateTime collectedAt,Metric metric,String flag,String group,String limitation,boolean plottable){}
}
