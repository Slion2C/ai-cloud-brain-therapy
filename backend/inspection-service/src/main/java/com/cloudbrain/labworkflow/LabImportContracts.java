package com.cloudbrain.labworkflow;
import java.util.*;
public final class LabImportContracts {
    private LabImportContracts(){}
    public record Issue(int row,String field,String severity,String message){}
    public record Row(int row,Map<String,String> values,String suggestedCode,List<Issue> issues){}
    public record Parsed(Map<String,String> metadata,List<Row> rows,List<Issue> issues){}
    public record View(Long id,Long orderId,String filename,String status,Parsed parsed,String fileHash,List<Object> audit){}
    public record Mapping(int row,String code){}
    public record Confirm(int version,boolean replaceConfirmed,List<Mapping> mappings){}
    public record Applied(Long importId,boolean duplicate,LabWorkflowContracts.Workspace workspace){}
}
