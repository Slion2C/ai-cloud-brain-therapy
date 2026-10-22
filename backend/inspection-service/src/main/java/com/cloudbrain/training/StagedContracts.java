package com.cloudbrain.training;

import com.cloudbrain.common.examai.ExamAiContracts.*;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.*;

/**
 * JSON shapes of a STAGED case. Stage 1 CONSULT, 2 ORDER, 3 RESULT; "stage 4" is the comparison shown once all three
 * are submitted. Stage 3 AI findings are also stored flattened on training_case (ai_findings_json / answer_key_json)
 * so the existing per-finding answering, preview gating and CSV rows are reused unchanged.
 */
public final class StagedContracts {
    private StagedContracts() {}
    public static final int CONSULT=1, ORDER=2, RESULT=3, LAST=RESULT;
    public static final Set<String> PROVENANCE_TYPES=Set.of("FICTIONAL","PUBLIC_DATASET","AUTHORIZED_DEIDENTIFIED");
    public static final Set<String> LEVELS=Set.of("REQUIRED","OPTIONAL","UNNECESSARY");
    public static final Set<String> LAB_FLAGS=Set.of("HIGH","LOW","NORMAL");

    // stage 1
    public static final Set<String> QUESTION_CATEGORIES=Set.of("问诊","查体");
    public static final int MAX_QUESTIONS=60;
    /**
     * With questions, a student normally first sees only age, gender, allergy history and chief complaint; the narrative
     * fields and each question's answer stay hidden until the stage is submitted or (per question) asked. Authorized
     * de-identified cases are an exception: the consented text is returned as a complete transcript. Without questions
     * the whole record is shown as before.
     */
    public record ConsultContent(Integer age, String gender, String allergyHistory, String chiefComplaint, String presentIllness,
            String pastHistory, String physicalExam, List<ConsultQuestion> questions, String triageSummary, String teachingSummary) {
        public ConsultContent(Integer age,String gender,String allergyHistory,String chiefComplaint,String presentIllness,String pastHistory,String physicalExam,
                              List<ConsultQuestion> questions,String triageSummary) {
            this(age,gender,allergyHistory,chiefComplaint,presentIllness,pastHistory,physicalExam,questions,triageSummary,null);
        }
        public ConsultContent(Integer age,String gender,String allergyHistory,String chiefComplaint,String presentIllness,String pastHistory,String physicalExam) {
            this(age,gender,allergyHistory,chiefComplaint,presentIllness,pastHistory,physicalExam,null,null,null);
        }
        public ConsultContent(Integer age,String gender,String allergyHistory,String chiefComplaint,String presentIllness,
                              String pastHistory,String physicalExam,List<ConsultQuestion> questions) {
            this(age,gender,allergyHistory,chiefComplaint,presentIllness,pastHistory,physicalExam,questions,null,null);
        }
        public boolean interactive() { return questions!=null && !questions.isEmpty(); }
    }
    /**
     * category is 问诊 or 查体; answer is null in the student view until the question was asked. after lists the questions that
     * unlock this one: it is offered once any of them was asked (none = offered from the start). Before submission the student
     * view only lists unlocked questions and never carries after.
     */
    public record ConsultQuestion(String id, String category, String prompt, String answer,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> after) {
        public ConsultQuestion(String id,String category,String prompt,String answer) { this(id,category,prompt,answer,null); }
        public boolean unlocked(Collection<String> asked) { return after==null || after.isEmpty() || after.stream().anyMatch(asked::contains); }
    }
    public record ConsultKey(String impression, String note, List<String> keyQuestions) {
        public ConsultKey(String impression,String note) { this(impression,note,null); }
    }
    /** asked keeps the order the student asked in; only the ask endpoint adds to it, a draft save keeps it as is. */
    public record ConsultAnswer(String impression, List<String> asked) {
        public ConsultAnswer(String impression) { this(impression,null); }
    }
    public record ConsultScore(int questionTotal, int totalAsked, int keyTotal, int keyAsked, List<String> missedKey) {}

    // stage 2: code is "EXAM:{itemId}" or "LAB:{itemId}"
    public record OrderOption(String code, String kind, String name, String category) {}
    public record OrderContent(List<OrderOption> options) {}
    public record OrderKeyItem(String code, String level, String reason) {}
    public record OrderKey(List<OrderKeyItem> items, String note) {}
    public record OrderPick(String code, String reason) {}
    public record OrderAnswer(List<OrderPick> picks) {}
    public record OrderScore(int requiredTotal, int requiredHit, List<String> missedRequired, List<String> unnecessaryPicked,
            List<String> optionalPicked) {}

    // stage 3: findings use one global index across exams, matching training_case.ai_findings_json
    public record ExamBlock(String itemName, String profile, int firstIndex, List<Source> sources, List<Finding> findings,
            List<String> qualityIssues, List<String> missingInformation) {}
    public record LabMetric(int index, String name, String value, String unit, String reference) {}
    public record LabBlock(String itemName, List<LabMetric> metrics) {}
    public record ResultContent(List<ExamBlock> exams, List<LabBlock> labs) {}
    public record LabKey(int index, String expected, String note) {}
    public record TeacherExam(String itemName, List<Finding> findings) {}
    public record ResultKey(List<LabKey> labs, List<TeacherExam> teacherFindings, String summary, String rationale) {
        public ResultKey(List<LabKey> labs,List<TeacherExam> teacherFindings) { this(labs,teacherFindings,null,null); }
    }
    public record LabJudge(int index, String flag) {}
    public record ResultAnswer(List<LabJudge> labs, String summary) {
        public ResultAnswer(List<LabJudge> labs) { this(labs,null); }
    }
    public record ResultScore(int findingTotal, int findingMatched, int labTotal, int labMatched, String assessment) {
        public ResultScore(int findingTotal,int findingMatched,int labTotal,int labMatched) {
            this(findingTotal,findingMatched,labTotal,labMatched,null);
        }
    }

    // LAB_READING: a single stage of type LAB. context is a short teacher-editable scene (e.g. "孕 32 周产检"),
    // age and gender are kept because reference ranges depend on them. Answers reuse ResultAnswer, scores ResultScore
    // with findingTotal 0.
    public static final String LAB="LAB";
    /** priors are earlier results of the same patient (teacher-written), shown as extra columns for comparison. */
    public record ReadingContent(Integer age, String gender, String context, List<LabBlock> labs, List<PriorLab> priors) {
        public ReadingContent(Integer age,String gender,String context,List<LabBlock> labs) { this(age,gender,context,labs,null); }
    }
    public record PriorLab(String label, List<LabBlock> labs) {}
    /** Without a script the case is the legacy per-metric HIGH/LOW/NORMAL reading; with one it is answered step by step. */
    public record ReadingKey(List<LabKey> labs, String note, LabScript script) {
        public ReadingKey(List<LabKey> labs,String note) { this(labs,note,null); }
    }

    // Scripted lab reading. The node list is fixed and the same for every student, so the maximum score never depends on the
    // path; a choice only changes what is revealed (result blocks, the senior doctor's or patient's reaction) and the feedback.
    // After a MULTI node, REQUIRED options the student skipped are revealed as ordered by the supervisor.
    public static final Set<String> NODE_TYPES=Set.of("MARK","SINGLE","MULTI","NUMBER");
    public static final Set<String> SCRIPT_KINDS=Set.of("MAIN","CALC","CREDIBILITY","TREND");
    public static final Set<String> SKILLS=Set.of("识别","归类","鉴别","计算","可信度","对比","下一步");
    public static final int MAX_NODES=12;
    /** SHOWN (up to 2 stars), AFTER_MARK (3 stars: ranges appear once the first MARK step is answered), UNTIL_SUBMIT (4+ stars). */
    public static final String SHOWN="SHOWN", AFTER_MARK="AFTER_MARK", UNTIL_SUBMIT="UNTIL_SUBMIT";
    public record LabScript(String kind, List<LabNode> nodes, List<RevealBlock> blocks) {}
    /**
     * MARK: tick the key abnormal metrics (targets; acceptable may be ticked without penalty). SINGLE: one option, scored by its
     * credit. MULTI: several options with REQUIRED / OPTIONAL / UNNECESSARY levels. NUMBER: a value within tolerance.
     * weight defaults to 1; skill labels the node for error statistics.
     */
    public record LabNode(String id, String type, String skill, String intro, String prompt, Double weight, List<Integer> targets,
            List<Integer> acceptable, List<LabOption> options, NumberKey number, String explain) {}
    /** credit for SINGLE, level and penalty for MULTI; reveal lists RevealBlock ids shown once this option was picked. */
    public record LabOption(String id, String text, Double credit, String level, Double penalty, String feedback, List<String> reveal) {}
    public record NumberKey(Double value, Double tolerance, String unit) {}
    /** A preset result (lab may be null) and/or a reaction line such as "上级医生：……". Values never change with the path. */
    public record RevealBlock(String id, String title, LabBlock lab, String reaction) {}
    /** One answered step: picks are option ids, marks metric indexes, value the NUMBER input. Also the step request body. */
    public record StepChoice(String node, List<String> picks, List<Integer> marks, Double value) {}
    public record ReadingAnswer(List<StepChoice> steps) {}
    public record StepScore(String node, double rate, double weight) {}
    public record ReadingScore(List<StepScore> steps, double rate) {}

    // student view of a scripted lab reading, built by the server; options never carry credit, level or feedback before answering
    public record ReadingView(Integer age, String gender, String context, String kind, String rangeMode, boolean rangesVisible,
            List<LabBlock> labs, List<PriorLab> priors, List<StepView> steps, StepPrompt current, int total) {}
    public record ChoiceView(String id, String text) {}
    /** unit is only set for NUMBER; metric picks for MARK use the indexes of labs. */
    public record StepPrompt(String id, String type, String intro, String prompt, List<ChoiceView> options, String unit) {}
    public record OptionFeedback(String id, String text, String level, boolean picked, String feedback) {}
    public record RevealedView(String id, String title, LabBlock lab, String reaction, boolean supervisor) {}
    /** An answered step: the prompt, the student's choice, the correct answer and what it revealed. */
    public record StepView(StepPrompt prompt, StepChoice answer, double rate, List<String> correct, List<Integer> targets,
            Double expectedValue, Double tolerance, List<OptionFeedback> feedback, List<RevealedView> revealed, String explain) {}

    // media copies owned by the case; refs look like "M1:2" (media id : page)
    public record Media(String id, String bucket, String key, String mime) {}
    public record PrivacyToken(int length, String hash) {}
    public record Privacy(String salt, List<PrivacyToken> tokens, List<String> mediaIssues) {}
}
