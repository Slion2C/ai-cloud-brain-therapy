package com.cloudbrain.bodymarker.service;

import com.cloudbrain.common.BusinessException;
import org.springframework.stereotype.Component;
import java.util.List;

@Component
public class BodyAnatomyCatalog {
    public record Part(String id, String label, String node, boolean organ, double markerX, double markerY,
                       List<String> allowedSides, List<String> allowedSurfaces, List<String> allowedLayers) {}
    private static Part part(String id, String label, String node, boolean organ, double x, double y, String... sides) {
        return new Part(id,label,node,organ,x,y,List.of(sides),
                organ ? List.of("INTERNAL") : id.equals("back") ? List.of("BACK") : List.of("FRONT","BACK"),
                organ ? List.of("DEEP") : List.of("SUPERFICIAL","DEEP"));
    }
    private static final List<Part> PARTS = List.of(
        part("head","头部","Head",false,50,10,"MIDLINE","LEFT","RIGHT","BILATERAL"),
        part("brain","脑部","Brain",true,50,10,"MIDLINE","LEFT","RIGHT","BILATERAL"),
        part("neck","颈部","Neck",false,50,22,"MIDLINE","LEFT","RIGHT"),
        part("chest","胸部","Chest",false,50,34,"MIDLINE","LEFT","RIGHT","BILATERAL"),
        part("heart","心脏","Heart",true,54,36,"NONE"),
        part("lung-left","左肺","Lung_L",true,56,34,"LEFT"),
        part("lung-right","右肺","Lung_R",true,44,34,"RIGHT"),
        part("abdomen","腹部","Abdomen",false,50,48,"MIDLINE","LEFT","RIGHT","BILATERAL"),
        part("liver","肝脏","Liver",true,44,44,"NONE"),
        part("stomach","胃","Stomach",true,55,46,"NONE"),
        part("kidney-left","左肾","Kidney_L",true,56,49,"LEFT"),
        part("kidney-right","右肾","Kidney_R",true,44,49,"RIGHT"),
        part("intestine","肠道","Intestine",true,50,53,"NONE"),
        part("pelvis","盆部","Pelvis",false,50,59,"MIDLINE","LEFT","RIGHT","BILATERAL"),
        part("left-arm","左上肢","Arm_L",false,72,40,"LEFT"),
        part("right-arm","右上肢","Arm_R",false,28,40,"RIGHT"),
        part("left-leg","左下肢","Leg_L",false,57,78,"LEFT"),
        part("right-leg","右下肢","Leg_R",false,43,78,"RIGHT"),
        part("back","背部","Back",false,50,43,"MIDLINE","LEFT","RIGHT","BILATERAL")
    );
    public List<Part> list() { return PARTS; }
    public Part require(String id) {
        return PARTS.stream().filter(p -> p.id().equals(id)).findFirst()
                .orElseThrow(() -> new BusinessException(400,"无效的标准人体部位"));
    }
    public Part validate(String id, String side, String surface, String layer) {
        Part p = require(id);
        if (side == null || surface == null || layer == null || !p.allowedSides().contains(side)
                || !p.allowedSurfaces().contains(surface) || !p.allowedLayers().contains(layer))
            throw new BusinessException(400,"侧别、前后侧或层级不适用于该部位");
        return p;
    }
}
