package com.cloudbrain.common.examai;

import java.util.*;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamAiContracts.ImageInput;

/** An explicit pair is selected by the physician, never inferred from equal page numbers. */
public final class ExamComparisonContracts {
    private ExamComparisonContracts() {}
    public record ImagePair(ImageInput previous, ImageInput current) {}
    public record Request(String profile, String previousContext, String currentContext, String limitations, List<ImagePair> pairs) {}
    public record Change(String structure, String category, String previousFinding, String currentFinding,
                         String summary, String origin, List<String> previousRefs, List<String> currentRefs, String limitation) {}
    public record Response(List<Change> changes) {}

    public static void validate(List<Change> changes, Set<String> previous, Set<String> current) {
        if(changes==null || changes.isEmpty() || changes.size()>36) throw new BusinessException("请保留1–36条对比结果");
        for(Change c:changes) {
            if(c==null || !text(c.structure(),200) || !text(c.summary(),2000) || !text(c.previousFinding(),2000)
                    || !text(c.currentFinding(),2000) || !text(c.limitation(),2000)
                    || !Set.of("SUSPECTED_NEW","INCREASED","DECREASED","NO_VISIBLE_CHANGE","INDETERMINATE").contains(Objects.toString(c.category(),""))
                    || !Set.of("IMAGE","REPORT","DEVICE","DOCTOR").contains(Objects.toString(c.origin(),""))
                    || c.previousRefs()==null || c.currentRefs()==null || c.previousRefs().isEmpty() || c.currentRefs().isEmpty()
                    || !previous.containsAll(c.previousRefs()) || !current.containsAll(c.currentRefs()))
                throw new BusinessException("对比结果字段或双侧来源无效，请重试或手工处理");
        }
    }
    private static boolean text(String v,int max){ return v!=null && !v.isBlank() && v.length()<=max; }
}
