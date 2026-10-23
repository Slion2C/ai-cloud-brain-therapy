package com.cloudbrain.common.examai;

import java.util.List;

public enum ExamProfile {
    HEAD_CT("头颅 CT", List.of("脑实质", "出血征象", "脑室及脑沟", "中线及占位效应", "颅骨"),
            "按切片顺序观察，区分脑窗、骨窗、未知窗，拼图须区分切片。仅描述所选切片，不能声称序列完整。"
            + "左右标记不清不推断侧别，无标尺不估计毫米值或中线移位距离，不从截图反推HU。"
            + "不能依据少量阴性切片排除脑出血或脑梗死。重要疑似征象优先列出并给出来源。",
            "资料范围—影像所见—提示—局限性"),
    CHEST_CT("胸部 CT", List.of("肺实质", "结节或肿块", "气道", "胸膜及胸腔", "纵隔"),
            "区分肺窗、纵隔窗、未知窗及增强状态，未说明增强时为未知。跨切片同一病灶不能按图片数计数。"
            + "无标尺不估计结节直径，单张阴性切片不能写双肺正常，无既往片不能写较前稳定或增大。"
            + "没有年龄、风险因素、结节大小及类型等适用条件时，不给出结节随访时间。不得当作胸片或肺动脉造影。",
            "扫描资料—分结构所见—主要提示—有依据的建议—局限性"),
    ECG_12LEAD("十二导联心电图", List.of("导联及记录质量", "心率及节律", "PR/QRS/QT/QTc", "P波及QRS", "ST-T"),
            "保留完整导联、速度、增益和校准标记。设备打印参数与设备诊断文字不是独立波形识别的证明。"
            + "首版不进行像素波形计量；仅抄录清晰设备参数或医生提供的数值，不能凭图估计精确间期、振幅、心率。"
            + "缺导联、模糊、伪差时说明缺口，缺乏相关导联及临床证据不能确诊急性心肌梗死。",
            "记录质量—心率与节律—参数—波形所见—心电图提示—局限性"),
    ABDOMINAL_US("腹部超声", List.of("肝", "胆囊及胆道", "胰", "脾", "肾"),
            "按医生明确的检查器官范围组织图像和切面，区分已提供、显示受限和未提供。"
            + "没有图像的器官不能写正常；无多普勒不能描述血流，无清楚测量标记不能估计尺寸。"
            + "静态图不能确认活动性、压痛或动态变化。胆囊息肉规则须满足医生确认的类型、尺寸和其他适用条件。",
            "检查范围—按器官所见—主要异常提示—有依据的建议—局限性");

    private final String label;
    private final List<String> structures;
    private final String rules;
    private final String outline;
    ExamProfile(String label, List<String> structures, String rules, String outline) {
        this.label = label; this.structures = structures; this.rules = rules; this.outline = outline;
    }
    public String label() { return label; }
    public List<String> structures() { return structures; }
    public String rules() { return rules; }
    public String outline() { return outline; }
    /** Observation-only instructions; report/advice rules remain separate. */
    public String recognitionPrompt() {
        return switch (this) {
            case HEAD_CT -> "识别所选头颅CT切片，优先提取可见密度异常、出血征象、占位效应、中线偏移、脑室异常及可见骨折。"
                    + "每处异常用一句写清部位、可靠侧别和主要影像特征，重要疑似征象优先，保留不确定性。"
                    + "不逐项罗列正常结构；缺少切片或窗位集中说明一次。侧别不清不推断，无可靠标尺不估算尺寸，不从截图反推HU，不能据所选切片排除出血或梗死。";
            case CHEST_CT -> "识别所选胸部CT切片，优先描述结节或肿块、实变或磨玻璃影、气道异常、胸腔积液、气胸及可见纵隔异常。"
                    + "每处异常用一句写清部位、形态及密度特征，同一病灶跨切片合并并保留来源。"
                    + "窗位或增强不明集中说明，不猜尺寸或病灶数量，不把单张阴性切片写为双肺正常，无既往片不写变化，本阶段不生成诊断或随访建议。";
            case ECG_12LEAD -> "识别十二导联心电图，优先提取节律异常、异常QRS及ST-T改变，每项用一句写清相关导联和波形特征。"
                    + "仅转录清晰的心率、PR、QRS、QT或QTc设备参数，标记设备来源，不凭像素估算数值。"
                    + "缺导联、校准不清或伪差集中说明一次；设备诊断文字单列为既有意见，不当作独立识别结论，不输出急性心肌梗死等确定诊断。";
            case ABDOMINAL_US -> "先依据解剖形态和标记辨认可见器官与切面，优先提取局灶性病变、结石或可疑强回声、管腔扩张、积液及实质回声异常。"
                    + "每处异常用一句写清器官或可定位结构、位置及关键回声特征，不确定器官名称时保留待核对。"
                    + "未显示器官集中列入资料缺口，不逐器官生成无法评价所见，不补写正常。无清晰测量不估尺寸，无多普勒不评血流，静态图不判断活动性或压痛。";
        };
    }
    public String selectedScope(int attachments) {
        return label + "；仅分析本次选中的" + attachments + "个附件及所选页面，以实际显示范围为限，不代表检查完整。";
    }
    public String scene() { return "EXAM_" + name(); }
}
