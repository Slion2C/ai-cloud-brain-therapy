package com.cloudbrain.examlesion.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamAiContracts.Finding;
import com.cloudbrain.examai.ExamAiTask;
import com.cloudbrain.examai.ExamAiTaskRepository;
import com.cloudbrain.examlesion.domain.ExamLesion;
import com.cloudbrain.examlesion.repository.ExamLesionRepository;
import com.cloudbrain.examorder.domain.ExamOrder;
import com.cloudbrain.examresult.domain.ExamResult;
import com.cloudbrain.examresult.dto.ExamLesionViewResponse;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.HashSet;
import java.util.Set;

@Service
public class ExamLesionService {
    private final ExamLesionRepository lesions;
    private final ExamAiTaskRepository tasks;
    private final ObjectMapper json;

    public ExamLesionService(ExamLesionRepository lesions, ExamAiTaskRepository tasks, ObjectMapper json) {
        this.lesions = lesions;
        this.tasks = tasks;
        this.json = json;
    }

    @Transactional
    public void publish(ExamOrder order, ExamResult result, Long acceptedDraftId) {
        lesions.deleteByExamResultId(result.getId());
        ExamAiTask analysis;
        if (acceptedDraftId != null) {
            ExamAiTask draft = tasks.findById(acceptedDraftId)
                    .orElseThrow(() -> new BusinessException("报告草稿不存在"));
            if (!order.getId().equals(draft.getOrderId()) || !"ADOPTED".equals(draft.getStatus()) || draft.getParentId() == null) {
                throw new BusinessException("报告草稿未正确采用，无法发布病灶定位");
            }
            analysis = tasks.findById(draft.getParentId())
                    .orElseThrow(() -> new BusinessException("检查所见任务不存在"));
        } else {
            analysis = tasks.findByOrderIdOrderByIdDesc(order.getId()).stream()
                    .filter(task -> "ANALYSIS".equals(task.getKind()) && "CHEST_CT".equals(task.getProfile()))
                    .filter(task -> "SUCCEEDED".equals(task.getStatus()) && task.getConfirmedJson() != null)
                    .findFirst().orElse(null);
            if (analysis == null) return;
        }
        if (analysis.getConfirmedJson() == null || !"CHEST_CT".equals(analysis.getProfile())) return;

        try {
            List<Finding> findings = json.readValue(analysis.getConfirmedJson(), new TypeReference<>() {});
            Set<String> lesionIds = new HashSet<>();
            for (Finding finding : findings) {
                if (finding == null || finding.lesion3d() == null || !"ABNORMAL".equals(finding.status())) continue;
                var lesion = finding.lesion3d();
                var coordinate = lesion.coordinates();
                if (!valid(lesion.lesionId(), lesion.organ(), lesion.side(), lesion.positionLabel(), coordinate)) {
                    throw new BusinessException("已确认病灶的三维坐标无效");
                }
                if (!lesionIds.add(lesion.lesionId())) throw new BusinessException("已确认病灶编号重复");
                lesions.save(new ExamLesion(
                        result.getId(), order.getId(), lesion.lesionId(), lesion.organ(), lesion.side(),
                        lesion.positionLabel(), coordinate.x(), coordinate.y(), coordinate.z(),
                        lesion.measurementText(), finding.description(), lesion.doctorNote(),
                        "DOCTOR_CONFIRMED", "CONFIRMED", analysis.getId(), analysis.getConfirmedVersion(),
                        result.getDoctor() == null ? null : result.getDoctor().getId()
                ));
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException("检查所见中的病灶定位无法读取");
        }
    }

    @Transactional(readOnly = true)
    public ExamLesionViewResponse view(ExamResult result) {
        if (!isChestCt(result)) return ExamLesionViewResponse.unsupported();
        List<ExamLesion> rows = lesions.findByExamResultIdOrderByIdAsc(result.getId());
        if (rows.isEmpty()) return ExamLesionViewResponse.empty();
        if (rows.stream().anyMatch(row -> !valid(row.getLesionId(), row.getOrgan(), row.getSide(), row.getPositionLabel(),
                new com.cloudbrain.common.examai.ExamAiContracts.Coordinates(row.getX(), row.getY(), row.getZ())))) {
            return ExamLesionViewResponse.unavailable(rows);
        }
        return ExamLesionViewResponse.ready(rows);
    }

    private boolean isChestCt(ExamResult result) {
        if (result == null || result.getExamItem() == null) return false;
        String item = result.getExamItem().replaceAll("\\s+", "");
        return item.contains("胸部CT");
    }

    private boolean valid(String lesionId, String organ, String side, String positionLabel,
                          com.cloudbrain.common.examai.ExamAiContracts.Coordinates coordinate) {
        return nonBlank(lesionId) && nonBlank(organ) && nonBlank(side) && nonBlank(positionLabel)
                && coordinate != null && validCoordinate(coordinate.x()) && validCoordinate(coordinate.y())
                && validCoordinate(coordinate.z());
    }

    private boolean validCoordinate(Double value) {
        return value != null && Double.isFinite(value) && value >= -1d && value <= 1d;
    }

    private boolean nonBlank(String value) { return value != null && !value.isBlank(); }
}
