package com.cloudbrain.admin.controller;

import com.cloudbrain.admin.domain.AdminAccount;
import com.cloudbrain.admin.repository.AdminAccountRepository;
import com.cloudbrain.admin.service.CurrentAdminService;
import com.cloudbrain.ai.config.service.AiProviderConfigService;
import com.cloudbrain.ai.config.service.AiProviderConfigService.AiProviderConfigSaveCommand;
import com.cloudbrain.ai.config.service.AiProviderConfigService.ChromaCommand;
import com.cloudbrain.ai.config.service.AiProviderConfigService.EffectiveAiConfig;
import com.cloudbrain.ai.config.service.AiProviderConfigService.EmbeddingCommand;
import com.cloudbrain.ai.config.service.AiProviderConfigService.LlmCommand;
import com.cloudbrain.ai.config.service.AiProviderConfigService.RagCommand;
import com.cloudbrain.ai.log.domain.AiCallLog;
import com.cloudbrain.ai.log.repository.AiCallLogRepository;
import com.cloudbrain.ai.prompt.domain.AiPromptTemplate;
import com.cloudbrain.ai.prompt.repository.AiPromptTemplateRepository;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import com.cloudbrain.config.AiRagProperties;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.department.repository.DepartmentRepository;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import com.cloudbrain.doctor.repository.DoctorRepository;
import com.cloudbrain.examorder.domain.ExamItem;
import com.cloudbrain.examorder.repository.ExamItemRepository;
import com.cloudbrain.laborder.domain.LabItem;
import com.cloudbrain.laborder.repository.LabItemRepository;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.repository.PatientRepository;
import com.cloudbrain.pharmacy.domain.PharmacyInventory;
import com.cloudbrain.pharmacy.repository.PharmacyInventoryRepository;
import com.cloudbrain.registration.domain.DoctorSchedule;
import com.cloudbrain.registration.repository.DoctorScheduleRepository;
import com.cloudbrain.rule.domain.ClinicalIndicatorRule;
import com.cloudbrain.rule.domain.DiseaseRule;
import com.cloudbrain.rule.repository.ClinicalIndicatorRuleRepository;
import com.cloudbrain.rule.repository.DiseaseRuleRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminManagementController {

    private static final Map<String, String> DOCTOR_ROLE_NAMES = Map.of(
            "doctor", "门诊医生",
            "exam", "检查医生",
            "lab", "检验医生",
            "pharmacy", "药房管理员"
    );

    private final CurrentAdminService currentAdminService;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final DoctorAccountRepository doctorAccountRepository;
    private final AdminAccountRepository adminAccountRepository;
    private final DepartmentRepository departmentRepository;
    private final ExamItemRepository examItemRepository;
    private final LabItemRepository labItemRepository;
    private final PharmacyInventoryRepository pharmacyInventoryRepository;
    private final DoctorScheduleRepository doctorScheduleRepository;
    private final AiCallLogRepository aiCallLogRepository;
    private final AiPromptTemplateRepository aiPromptTemplateRepository;
    private final DiseaseRuleRepository diseaseRuleRepository;
    private final ClinicalIndicatorRuleRepository clinicalIndicatorRuleRepository;
    private final AiProviderConfigService aiProviderConfigService;
    private final AiRagProperties aiRagProperties;
    private final PasswordEncoder passwordEncoder;

    public AdminManagementController(CurrentAdminService currentAdminService,
                                     PatientRepository patientRepository,
                                     DoctorRepository doctorRepository,
                                     DoctorAccountRepository doctorAccountRepository,
                                     AdminAccountRepository adminAccountRepository,
                                     DepartmentRepository departmentRepository,
                                     ExamItemRepository examItemRepository,
                                     LabItemRepository labItemRepository,
                                     PharmacyInventoryRepository pharmacyInventoryRepository,
                                     DoctorScheduleRepository doctorScheduleRepository,
                                     AiCallLogRepository aiCallLogRepository,
                                     AiPromptTemplateRepository aiPromptTemplateRepository,
                                     DiseaseRuleRepository diseaseRuleRepository,
                                     ClinicalIndicatorRuleRepository clinicalIndicatorRuleRepository,
                                     AiProviderConfigService aiProviderConfigService,
                                     AiRagProperties aiRagProperties,
                                     PasswordEncoder passwordEncoder) {
        this.currentAdminService = currentAdminService;
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.doctorAccountRepository = doctorAccountRepository;
        this.adminAccountRepository = adminAccountRepository;
        this.departmentRepository = departmentRepository;
        this.examItemRepository = examItemRepository;
        this.labItemRepository = labItemRepository;
        this.pharmacyInventoryRepository = pharmacyInventoryRepository;
        this.doctorScheduleRepository = doctorScheduleRepository;
        this.aiCallLogRepository = aiCallLogRepository;
        this.aiPromptTemplateRepository = aiPromptTemplateRepository;
        this.diseaseRuleRepository = diseaseRuleRepository;
        this.clinicalIndicatorRuleRepository = clinicalIndicatorRuleRepository;
        this.aiProviderConfigService = aiProviderConfigService;
        this.aiRagProperties = aiRagProperties;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping("/users/patients")
    public Result<List<PatientResponse>> patients(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(patientRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(PatientResponse::from)
                .toList());
    }

    @PostMapping("/patient/save")
    public Result<PatientResponse> savePatient(@RequestHeader("Authorization") String authorization,
                                               @RequestBody PatientSaveRequest request) {
        requireAdmin(authorization);
        String username = normalizeRequired(request.username(), "患者账号不能为空");
        String name = normalizeRequired(request.name(), "患者姓名不能为空");
        String phone = normalizeRequired(request.phone(), "患者手机号不能为空");
        Integer age = request.age();
        if (age != null && (age < 0 || age > 120)) {
            throw new BusinessException(400, "患者年龄必须在0到120之间");
        }
        String gender = normalizeOptional(request.gender());
        String allergyHistory = normalizeOptional(request.allergyHistory());
        String pastHistory = normalizeOptional(request.pastHistory());
        String currentMedication = normalizeOptional(request.currentMedication());

        Patient patient;
        if (request.patientId() == null) {
            if (patientRepository.existsByUsername(username)) {
                throw new BusinessException(400, "患者账号已存在");
            }
            String password = normalizeRequired(request.password(), "新建患者账号必须填写密码");
            patient = new Patient(username, passwordEncoder.encode(password), name, phone);
        } else {
            patient = patientRepository.findById(request.patientId())
                    .orElseThrow(() -> new BusinessException(404, "患者账号不存在"));
            patientRepository.findByUsername(username)
                    .filter(existing -> !existing.getId().equals(request.patientId()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "患者账号已存在");
                    });
            if (!patient.getUsername().equals(username)) {
                throw new BusinessException(400, "患者账号用户名不允许修改");
            }
            String password = normalizeOptional(request.password());
            if (password != null && !password.isBlank()) {
                patient.updatePassword(passwordEncoder.encode(password));
            }
        }
        patient.updateProfile(name, age, gender, phone, allergyHistory, pastHistory, currentMedication);
        return Result.success(PatientResponse.from(patientRepository.save(patient)));
    }

    @PostMapping("/patient/status")
    public Result<PatientResponse> updatePatientStatus(@RequestHeader("Authorization") String authorization,
                                                       @RequestBody PatientStatusRequest request) {
        requireAdmin(authorization);
        if (request.patientId() == null) {
            throw new BusinessException(400, "患者账号ID不能为空");
        }
        if (request.enabled() == null) {
            throw new BusinessException(400, "启用状态不能为空");
        }
        Patient patient = patientRepository.findById(request.patientId())
                .orElseThrow(() -> new BusinessException(404, "患者账号不存在"));
        patient.setEnabled(request.enabled());
        return Result.success(PatientResponse.from(patientRepository.save(patient)));
    }
    @GetMapping("/users/doctors")
    public Result<List<DoctorAccountResponse>> doctorAccounts(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(doctorAccountRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(DoctorAccountResponse::from)
                .toList());
    }

    @PostMapping("/doctor-account/save")
    public Result<DoctorAccountResponse> saveDoctorAccount(@RequestHeader("Authorization") String authorization,
                                                           @RequestBody DoctorAccountSaveRequest request) {
        requireAdmin(authorization);
        String username = normalizeRequired(request.username(), "医生账号不能为空");
        String name = normalizeRequired(request.name(), "医生姓名不能为空");
        String roleId = normalizeRequired(request.roleId(), "医生角色不能为空");
        String roleName = normalizeOptional(request.roleName());
        if (roleName == null || roleName.isBlank()) {
            roleName = DOCTOR_ROLE_NAMES.get(roleId);
        }
        if (roleName == null || roleName.isBlank()) {
            throw new BusinessException(400, "医生角色不合法");
        }
        String departmentName = normalizeOptional(request.departmentName());
        String title = normalizeOptional(request.title());
        Doctor linkedDoctor = linkedDoctor(request.linkedDoctorId());

        DoctorAccount account;
        if (request.doctorAccountId() == null) {
            if (doctorAccountRepository.existsByUsername(username)) {
                throw new BusinessException(400, "医生账号已存在");
            }
            String password = normalizeRequired(request.password(), "新建医生账号必须填写密码");
            account = new DoctorAccount(username, passwordEncoder.encode(password), name, roleId, roleName,
                    departmentName, title, linkedDoctor);
        } else {
            account = doctorAccountRepository.findById(request.doctorAccountId())
                    .orElseThrow(() -> new BusinessException(404, "医生账号不存在"));
            doctorAccountRepository.findByUsername(username)
                    .filter(existing -> !existing.getId().equals(request.doctorAccountId()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "医生账号已存在");
                    });
            if (!account.getUsername().equals(username)) {
                throw new BusinessException(400, "医生账号用户名不允许修改");
            }
            account.updateProfile(name, roleId, roleName, departmentName, title, linkedDoctor);
            String password = normalizeOptional(request.password());
            if (password != null && !password.isBlank()) {
                account.updatePassword(passwordEncoder.encode(password));
            }
        }
        return Result.success(DoctorAccountResponse.from(doctorAccountRepository.save(account)));
    }

    @PostMapping("/doctor-account/status")
    public Result<DoctorAccountResponse> updateDoctorAccountStatus(@RequestHeader("Authorization") String authorization,
                                                                   @RequestBody DoctorAccountStatusRequest request) {
        requireAdmin(authorization);
        if (request.doctorAccountId() == null) {
            throw new BusinessException(400, "医生账号ID不能为空");
        }
        if (request.enabled() == null) {
            throw new BusinessException(400, "启用状态不能为空");
        }
        DoctorAccount account = doctorAccountRepository.findById(request.doctorAccountId())
                .orElseThrow(() -> new BusinessException(404, "医生账号不存在"));
        account.setEnabled(request.enabled());
        return Result.success(DoctorAccountResponse.from(doctorAccountRepository.save(account)));
    }

    @GetMapping("/users/admins")
    public Result<List<AdminAccountResponse>> adminAccounts(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(adminAccountRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(AdminAccountResponse::from)
                .toList());
    }

    @GetMapping("/departments")
    public Result<List<DepartmentResponse>> departments(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(departmentRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(DepartmentResponse::from)
                .toList());
    }

    @PostMapping("/department/save")
    public Result<DepartmentResponse> saveDepartment(@RequestHeader("Authorization") String authorization,
                                                     @RequestBody DepartmentSaveRequest request) {
        requireAdmin(authorization);
        String name = normalizeRequired(request.name(), "科室名称不能为空");
        String description = normalizeOptional(request.description());
        Department department;
        if (request.departmentId() == null) {
            if (departmentRepository.existsByName(name)) {
                throw new BusinessException(400, "科室名称已存在");
            }
            department = new Department(name, description);
        } else {
            department = departmentRepository.findById(request.departmentId())
                    .orElseThrow(() -> new BusinessException(404, "科室不存在"));
            departmentRepository.findByName(name)
                    .filter(existing -> !existing.getId().equals(request.departmentId()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "科室名称已存在");
                    });
            department.update(name, description);
        }
        return Result.success(DepartmentResponse.from(departmentRepository.save(department)));
    }

    @PostMapping("/department/status")
    public Result<DepartmentResponse> updateDepartmentStatus(@RequestHeader("Authorization") String authorization,
                                                            @RequestBody DepartmentStatusRequest request) {
        requireAdmin(authorization);
        if (request.departmentId() == null) {
            throw new BusinessException(400, "科室ID不能为空");
        }
        if (request.enabled() == null) {
            throw new BusinessException(400, "启用状态不能为空");
        }
        Department department = departmentRepository.findById(request.departmentId())
                .orElseThrow(() -> new BusinessException(404, "科室不存在"));
        department.setEnabled(request.enabled());
        return Result.success(DepartmentResponse.from(departmentRepository.save(department)));
    }

    @GetMapping("/doctors")
    public Result<List<DoctorResponse>> doctors(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(doctorRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(DoctorResponse::from)
                .toList());
    }

    @GetMapping("/schedules")
    public Result<List<ScheduleResponse>> schedules(@RequestHeader("Authorization") String authorization,
                                                    @RequestParam(required = false) Long doctorId,
                                                    @RequestParam(required = false) LocalDate dateFrom,
                                                    @RequestParam(required = false) LocalDate dateTo) {
        requireAdmin(authorization);
        List<DoctorSchedule> schedules = doctorScheduleRepository.findAll(Sort.by(
                Sort.Order.asc("scheduleDate"), Sort.Order.asc("timeSlot"), Sort.Order.asc("id")));
        return Result.success(schedules.stream()
                .filter(schedule -> doctorId == null || schedule.getDoctor().getId().equals(doctorId))
                .filter(schedule -> dateFrom == null || !schedule.getScheduleDate().isBefore(dateFrom))
                .filter(schedule -> dateTo == null || !schedule.getScheduleDate().isAfter(dateTo))
                .map(ScheduleResponse::from)
                .toList());
    }

    @PostMapping("/schedule/save")
    public Result<ScheduleResponse> saveSchedule(@RequestHeader("Authorization") String authorization,
                                                 @RequestBody ScheduleSaveRequest request) {
        requireAdmin(authorization);
        Doctor doctor = doctorRepository.findById(requiredId(request.doctorId(), "doctorId is required"))
                .orElseThrow(() -> new BusinessException(404, "doctor not found"));
        LocalDate scheduleDate = requiredDate(request.scheduleDate(), "scheduleDate is required");
        String timeSlot = normalizeRequired(request.timeSlot(), "timeSlot is required");
        int totalQuota = positive(request.totalQuota(), "totalQuota must be greater than 0");
        int leftQuota = boundedQuota(request.leftQuota(), totalQuota);

        DoctorSchedule schedule;
        if (request.scheduleId() == null) {
            doctorScheduleRepository.findByDoctorIdAndScheduleDateAndTimeSlot(doctor.getId(), scheduleDate, timeSlot)
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "schedule already exists");
                    });
            schedule = new DoctorSchedule(doctor, scheduleDate, timeSlot, totalQuota, leftQuota);
        } else {
            schedule = doctorScheduleRepository.findById(request.scheduleId())
                    .orElseThrow(() -> new BusinessException(404, "schedule not found"));
            doctorScheduleRepository.findByDoctorIdAndScheduleDateAndTimeSlot(doctor.getId(), scheduleDate, timeSlot)
                    .filter(existing -> !existing.getId().equals(request.scheduleId()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "schedule already exists");
                    });
            schedule.setDoctor(doctor);
            schedule.update(scheduleDate, timeSlot, totalQuota, leftQuota);
        }
        if (request.enabled() != null) {
            schedule.setEnabled(request.enabled());
        }
        DoctorSchedule savedSchedule = doctorScheduleRepository.save(schedule);
        return Result.success(ScheduleResponse.from(doctorScheduleRepository.findById(savedSchedule.getId()).orElse(savedSchedule)));
    }

    @PostMapping("/schedule/status")
    public Result<ScheduleResponse> updateScheduleStatus(@RequestHeader("Authorization") String authorization,
                                                         @RequestBody ScheduleStatusRequest request) {
        requireAdmin(authorization);
        if (request.scheduleId() == null) {
            throw new BusinessException(400, "scheduleId is required");
        }
        if (request.enabled() == null) {
            throw new BusinessException(400, "enabled is required");
        }
        DoctorSchedule schedule = doctorScheduleRepository.findById(request.scheduleId())
                .orElseThrow(() -> new BusinessException(404, "schedule not found"));
        schedule.setEnabled(request.enabled());
        DoctorSchedule savedSchedule = doctorScheduleRepository.save(schedule);
        return Result.success(ScheduleResponse.from(doctorScheduleRepository.findById(savedSchedule.getId()).orElse(savedSchedule)));
    }

    @PostMapping("/schedule/ai-generate")
    public Result<List<ScheduleResponse>> generateSchedules(@RequestHeader("Authorization") String authorization,
                                                            @RequestBody ScheduleGenerateRequest request) {
        requireAdmin(authorization);
        Doctor doctor = doctorRepository.findById(requiredId(request.doctorId(), "doctorId is required"))
                .orElseThrow(() -> new BusinessException(404, "doctor not found"));
        LocalDate startDate = request.startDate() == null ? LocalDate.now().plusDays(1) : request.startDate();
        int days = request.days() == null ? 7 : request.days();
        if (days <= 0 || days > 31) {
            throw new BusinessException(400, "days must be between 1 and 31");
        }
        int totalQuota = request.totalQuota() == null ? 30 : positive(request.totalQuota(), "totalQuota must be greater than 0");
        List<String> slots = request.timeSlots() == null || request.timeSlots().isEmpty()
                ? List.of("08:00-12:00", "14:00-17:00")
                : request.timeSlots().stream().map(AdminManagementController::normalizeOptional)
                .filter(slot -> slot != null && !slot.isBlank()).toList();
        if (slots.isEmpty()) {
            throw new BusinessException(400, "timeSlots cannot be empty");
        }
        for (int i = 0; i < days; i++) {
            LocalDate date = startDate.plusDays(i);
            for (String slot : slots) {
                doctorScheduleRepository.findByDoctorIdAndScheduleDateAndTimeSlot(doctor.getId(), date, slot)
                        .orElseGet(() -> doctorScheduleRepository.save(
                                new DoctorSchedule(doctor, date, slot, totalQuota, totalQuota)));
            }
        }
        return Result.success(doctorScheduleRepository.findByDoctorIdOrderByScheduleDateAscTimeSlotAsc(doctor.getId()).stream()
                .filter(schedule -> !schedule.getScheduleDate().isBefore(startDate))
                .filter(schedule -> !schedule.getScheduleDate().isAfter(startDate.plusDays(days - 1L)))
                .map(ScheduleResponse::from)
                .toList());
    }
    @GetMapping("/exam-items")
    public Result<List<ExamItemResponse>> examItems(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(examItemRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(ExamItemResponse::from)
                .toList());
    }

    @GetMapping("/lab-items")
    public Result<List<LabItemResponse>> labItems(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(labItemRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(LabItemResponse::from)
                .toList());
    }
    @GetMapping("/drugs")
    public Result<List<DrugResponse>> drugs(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(pharmacyInventoryRepository.findAll(Sort.by(Sort.Direction.ASC, "drugName", "specification")).stream()
                .map(DrugResponse::from)
                .toList());
    }

    @PostMapping("/drug/save")
    public Result<DrugResponse> saveDrug(@RequestHeader("Authorization") String authorization,
                                         @RequestBody DrugSaveRequest request) {
        requireAdmin(authorization);
        String drugName = normalizeRequired(request.drugName(), "药品名称不能为空");
        String specification = normalizeRequired(request.specification(), "药品规格不能为空");
        int stockQuantity = nonNegative(request.stockQuantity(), "库存数量不能小于 0");
        int warningThreshold = nonNegative(request.warningThreshold(), "预警阈值不能小于 0");

        PharmacyInventory inventory;
        if (request.drugId() == null) {
            if (pharmacyInventoryRepository.existsByDrugNameAndSpecification(drugName, specification)) {
                throw new BusinessException(400, "药品名称和规格已存在");
            }
            inventory = new PharmacyInventory(drugName, specification, stockQuantity, warningThreshold);
        } else {
            inventory = pharmacyInventoryRepository.findById(request.drugId())
                    .orElseThrow(() -> new BusinessException(404, "药品不存在"));
            pharmacyInventoryRepository.findByDrugNameAndSpecification(drugName, specification)
                    .filter(existing -> !existing.getId().equals(request.drugId()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "药品名称和规格已存在");
                    });
            inventory.updateBasicInfo(drugName, specification, stockQuantity, warningThreshold);
        }
        return Result.success(DrugResponse.from(pharmacyInventoryRepository.save(inventory)));
    }

    @PostMapping("/drug/status")
    public Result<DrugResponse> updateDrugStatus(@RequestHeader("Authorization") String authorization,
                                                 @RequestBody DrugStatusRequest request) {
        requireAdmin(authorization);
        if (request.drugId() == null) {
            throw new BusinessException(400, "药品ID不能为空");
        }
        if (request.enabled() == null) {
            throw new BusinessException(400, "启用状态不能为空");
        }
        PharmacyInventory inventory = pharmacyInventoryRepository.findById(request.drugId())
                .orElseThrow(() -> new BusinessException(404, "药品不存在"));
        inventory.setEnabled(request.enabled());
        return Result.success(DrugResponse.from(pharmacyInventoryRepository.save(inventory)));
    }

    @GetMapping("/ai-logs")
    public Result<List<AiCallLogResponse>> aiLogs(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(aiCallLogRepository.findAll(
                        PageRequest.of(0, 50, Sort.by(Sort.Direction.DESC, "createdAt"))).stream()
                .map(AiCallLogResponse::from)
                .toList());
    }

    @GetMapping("/ai-prompts")
    public Result<List<AiPromptTemplateResponse>> aiPrompts(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(aiPromptTemplateRepository.findAll(Sort.by(Sort.Direction.ASC, "scene")).stream()
                .map(AiPromptTemplateResponse::from)
                .toList());
    }

    @PostMapping("/ai-prompts/save")
    public Result<AiPromptTemplateResponse> saveAiPrompt(@RequestHeader("Authorization") String authorization,
                                                         @RequestBody AiPromptSaveRequest request) {
        requireAdmin(authorization);
        String scene = normalizeRequired(request.scene(), "Prompt 场景不能为空");
        String name = normalizeRequired(request.name(), "Prompt 名称不能为空");
        String templateContent = normalizeRequired(request.templateContent(), "Prompt 内容不能为空");
        String version = normalizeOptional(request.version());

        AiPromptTemplate template;
        if (request.id() == null) {
            if (aiPromptTemplateRepository.existsByScene(scene)) {
                throw new BusinessException(400, "Prompt 场景已存在");
            }
            template = new AiPromptTemplate(scene, name, templateContent);
        } else {
            template = aiPromptTemplateRepository.findById(request.id())
                    .orElseThrow(() -> new BusinessException(404, "Prompt 模板不存在"));
            if (!template.getScene().equals(scene)) {
                throw new BusinessException(400, "Prompt 场景不允许修改");
            }
        }
        template.update(name, templateContent, version, request.enabled());
        return Result.success(AiPromptTemplateResponse.from(aiPromptTemplateRepository.save(template)));
    }

    @PostMapping("/ai-prompts/status")
    public Result<AiPromptTemplateResponse> updateAiPromptStatus(@RequestHeader("Authorization") String authorization,
                                                                 @RequestBody AiPromptStatusRequest request) {
        requireAdmin(authorization);
        if (request.id() == null) {
            throw new BusinessException(400, "Prompt ID 不能为空");
        }
        if (request.enabled() == null) {
            throw new BusinessException(400, "启用状态不能为空");
        }
        AiPromptTemplate template = aiPromptTemplateRepository.findById(request.id())
                .orElseThrow(() -> new BusinessException(404, "Prompt 模板不存在"));
        template.setEnabled(request.enabled());
        return Result.success(AiPromptTemplateResponse.from(aiPromptTemplateRepository.save(template)));
    }

    @GetMapping("/disease-rules")
    public Result<List<DiseaseRuleResponse>> diseaseRules(@RequestHeader("Authorization") String authorization,
                                                          @RequestParam(required = false) String keyword) {
        requireAdmin(authorization);
        String normalized = normalizeOptional(keyword);
        return Result.success(diseaseRuleRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .filter(rule -> normalized == null || containsRuleText(normalized, rule.getDiseaseName(),
                        rule.getAliases(), rule.getDepartmentName(), rule.getSymptomKeywords()))
                .map(DiseaseRuleResponse::from)
                .toList());
    }

    @PostMapping("/disease-rule/save")
    public Result<DiseaseRuleResponse> saveDiseaseRule(@RequestHeader("Authorization") String authorization,
                                                       @RequestBody DiseaseRuleSaveRequest request) {
        requireAdmin(authorization);
        String diseaseName = normalizeRequired(request.diseaseName(), "疾病名称不能为空");
        DiseaseRule rule;
        if (request.id() == null) {
            diseaseRuleRepository.findByDiseaseName(diseaseName).ifPresent(existing -> {
                throw new BusinessException(400, "疾病规则已存在");
            });
            rule = new DiseaseRule(diseaseName);
        } else {
            rule = diseaseRuleRepository.findById(request.id())
                    .orElseThrow(() -> new BusinessException(404, "疾病规则不存在"));
            diseaseRuleRepository.findByDiseaseName(diseaseName)
                    .filter(existing -> !existing.getId().equals(request.id()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "疾病规则已存在");
                    });
        }
        rule.update(diseaseName, normalizeOptional(request.aliases()), normalizeOptional(request.departmentName()),
                normalizeOptional(request.symptomKeywords()), normalizeOptional(request.riskLevel()),
                normalizeOptional(request.dietAdvice()), normalizeOptional(request.lifestyleAdvice()),
                normalizeOptional(request.exerciseAdvice()), normalizeOptional(request.medicationNotes()),
                normalizeOptional(request.followUpReminder()), request.enabled());
        return Result.success(DiseaseRuleResponse.from(diseaseRuleRepository.save(rule)));
    }

    @PostMapping("/disease-rule/status")
    public Result<DiseaseRuleResponse> updateDiseaseRuleStatus(@RequestHeader("Authorization") String authorization,
                                                               @RequestBody RuleStatusRequest request) {
        requireAdmin(authorization);
        if (request.id() == null || request.enabled() == null) {
            throw new BusinessException(400, "规则 ID 和启用状态不能为空");
        }
        DiseaseRule rule = diseaseRuleRepository.findById(request.id())
                .orElseThrow(() -> new BusinessException(404, "疾病规则不存在"));
        rule.setEnabled(request.enabled());
        return Result.success(DiseaseRuleResponse.from(diseaseRuleRepository.save(rule)));
    }

    @GetMapping("/indicator-rules")
    public Result<List<ClinicalIndicatorRuleResponse>> indicatorRules(@RequestHeader("Authorization") String authorization,
                                                                      @RequestParam(required = false) String resultType,
                                                                      @RequestParam(required = false) String keyword) {
        requireAdmin(authorization);
        String type = normalizeOptional(resultType);
        String normalized = normalizeOptional(keyword);
        return Result.success(clinicalIndicatorRuleRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .filter(rule -> type == null || rule.getResultType().equalsIgnoreCase(type))
                .filter(rule -> normalized == null || containsRuleText(normalized, rule.getItemName(),
                        rule.getIndicatorName(), rule.getAbnormalKeywords(), rule.getExplanation(), rule.getSuggestion()))
                .map(ClinicalIndicatorRuleResponse::from)
                .toList());
    }

    @PostMapping("/indicator-rule/save")
    public Result<ClinicalIndicatorRuleResponse> saveIndicatorRule(@RequestHeader("Authorization") String authorization,
                                                                   @RequestBody ClinicalIndicatorRuleSaveRequest request) {
        requireAdmin(authorization);
        String resultType = normalizeRequired(request.resultType(), "结果类型不能为空").toUpperCase();
        if (!List.of("EXAM", "LAB").contains(resultType)) {
            throw new BusinessException(400, "结果类型必须为 EXAM 或 LAB");
        }
        String itemName = normalizeRequired(request.itemName(), "项目名称不能为空");
        String indicatorName = normalizeRequired(request.indicatorName(), "指标名称不能为空");

        ClinicalIndicatorRule rule;
        if (request.id() == null) {
            clinicalIndicatorRuleRepository.findByResultTypeAndItemNameAndIndicatorName(resultType, itemName, indicatorName)
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "指标规则已存在");
                    });
            rule = new ClinicalIndicatorRule(resultType, itemName, indicatorName);
        } else {
            rule = clinicalIndicatorRuleRepository.findById(request.id())
                    .orElseThrow(() -> new BusinessException(404, "指标规则不存在"));
            clinicalIndicatorRuleRepository.findByResultTypeAndItemNameAndIndicatorName(resultType, itemName, indicatorName)
                    .filter(existing -> !existing.getId().equals(request.id()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "指标规则已存在");
                    });
        }
        rule.update(resultType, itemName, indicatorName, normalizeOptional(request.normalRange()),
                normalizeOptional(request.abnormalKeywords()), normalizeOptional(request.riskLevel()),
                normalizeOptional(request.explanation()), normalizeOptional(request.suggestion()), request.enabled());
        return Result.success(ClinicalIndicatorRuleResponse.from(clinicalIndicatorRuleRepository.save(rule)));
    }

    @PostMapping("/indicator-rule/status")
    public Result<ClinicalIndicatorRuleResponse> updateIndicatorRuleStatus(@RequestHeader("Authorization") String authorization,
                                                                          @RequestBody RuleStatusRequest request) {
        requireAdmin(authorization);
        if (request.id() == null || request.enabled() == null) {
            throw new BusinessException(400, "规则 ID 和启用状态不能为空");
        }
        ClinicalIndicatorRule rule = clinicalIndicatorRuleRepository.findById(request.id())
                .orElseThrow(() -> new BusinessException(404, "指标规则不存在"));
        rule.setEnabled(request.enabled());
        return Result.success(ClinicalIndicatorRuleResponse.from(clinicalIndicatorRuleRepository.save(rule)));
    }

    @GetMapping("/ai-config")
    public Result<AiConfigResponse> aiConfig(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(AiConfigResponse.from(aiProviderConfigService.effectiveConfig()));
    }

    @PostMapping("/ai-config/save")
    public Result<AiConfigResponse> saveAiConfig(@RequestHeader("Authorization") String authorization,
                                                 @RequestBody AiConfigSaveRequest request) {
        requireAdmin(authorization);
        return Result.success(AiConfigResponse.from(aiProviderConfigService.save(request.toCommand())));
    }

    private AdminAccount requireAdmin(String authorization) {
        return currentAdminService.requireAdmin(authorization);
    }

    private Doctor linkedDoctor(Long linkedDoctorId) {
        if (linkedDoctorId == null) {
            return null;
        }
        return doctorRepository.findById(linkedDoctorId)
                .orElseThrow(() -> new BusinessException(404, "关联医生不存在"));
    }

    private static String normalizeRequired(String value, String message) {
        String normalized = normalizeOptional(value);
        if (normalized == null || normalized.isBlank()) {
            throw new BusinessException(400, message);
        }
        return normalized;
    }

    private static String normalizeOptional(String value) {
        return value == null ? null : value.trim();
    }

    private static boolean containsRuleText(String keyword, String... values) {
        if (keyword == null || keyword.isBlank()) {
            return true;
        }
        for (String value : values) {
            if (value != null && value.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static Long requiredId(Long value, String message) {
        if (value == null) {
            throw new BusinessException(400, message);
        }
        return value;
    }

    private static LocalDate requiredDate(LocalDate value, String message) {
        if (value == null) {
            throw new BusinessException(400, message);
        }
        return value;
    }

    private static int positive(Integer value, String message) {
        if (value == null || value <= 0) {
            throw new BusinessException(400, message);
        }
        return value;
    }

    private static int boundedQuota(Integer value, int totalQuota) {
        int normalized = value == null ? totalQuota : value;
        if (normalized < 0 || normalized > totalQuota) {
            throw new BusinessException(400, "leftQuota must be between 0 and totalQuota");
        }
        return normalized;
    }

    private static int nonNegative(Integer value, String message) {
        int normalized = value == null ? 0 : value;
        if (normalized < 0) {
            throw new BusinessException(400, message);
        }
        return normalized;
    }

    public record PatientSaveRequest(Long patientId, String username, String password, String name, String phone,
                                     Integer age, String gender, String allergyHistory, String pastHistory,
                                     String currentMedication) {
    }

    public record PatientStatusRequest(Long patientId, Boolean enabled) {
    }
    public record DoctorAccountSaveRequest(Long doctorAccountId, String username, String password, String name,
                                           String roleId, String roleName, String departmentName, String title,
                                           Long linkedDoctorId) {
    }

    public record DoctorAccountStatusRequest(Long doctorAccountId, Boolean enabled) {
    }

    public record DepartmentSaveRequest(Long departmentId, String name, String description) {
    }

    public record DepartmentStatusRequest(Long departmentId, Boolean enabled) {
    }
    public record DrugSaveRequest(Long drugId, String drugName, String specification,
                                  Integer stockQuantity, Integer warningThreshold) {
    }

    public record DrugStatusRequest(Long drugId, Boolean enabled) {
    }

    public record ScheduleSaveRequest(Long scheduleId, Long doctorId, LocalDate scheduleDate, String timeSlot,
                                      Integer totalQuota, Integer leftQuota, Boolean enabled) {
    }

    public record ScheduleStatusRequest(Long scheduleId, Boolean enabled) {
    }

    public record ScheduleGenerateRequest(Long doctorId, LocalDate startDate, Integer days, Integer totalQuota,
                                          List<String> timeSlots) {
    }

    public record AiPromptSaveRequest(Long id, String scene, String name, String templateContent,
                                      String version, Boolean enabled) {
    }

    public record AiPromptStatusRequest(Long id, Boolean enabled) {
    }

    public record DiseaseRuleSaveRequest(Long id, String diseaseName, String aliases, String departmentName,
                                         String symptomKeywords, String riskLevel, String dietAdvice,
                                         String lifestyleAdvice, String exerciseAdvice, String medicationNotes,
                                         String followUpReminder, Boolean enabled) {
    }

    public record ClinicalIndicatorRuleSaveRequest(Long id, String resultType, String itemName, String indicatorName,
                                                   String normalRange, String abnormalKeywords, String riskLevel,
                                                   String explanation, String suggestion, Boolean enabled) {
    }

    public record RuleStatusRequest(Long id, Boolean enabled) {
    }

    public record PatientResponse(Long patientId, String username, String name, String phone, Integer age,
                                  String gender, Boolean enabled) {
        static PatientResponse from(Patient patient) {
            return new PatientResponse(patient.getId(), patient.getUsername(), patient.getName(), patient.getPhone(),
                    patient.getAge(), patient.getGender(), patient.getEnabled());
        }
    }

    public record DoctorAccountResponse(Long doctorAccountId, String username, String name, String roleId,
                                        String roleName, String departmentName, String title, Long linkedDoctorId,
                                        Boolean enabled) {
        static DoctorAccountResponse from(DoctorAccount account) {
            Long linkedDoctorId = account.getLinkedDoctor() == null ? null : account.getLinkedDoctor().getId();
            return new DoctorAccountResponse(account.getId(), account.getUsername(), account.getName(),
                    account.getRoleId(), account.getRoleName(), account.getDepartmentName(), account.getTitle(),
                    linkedDoctorId, account.getEnabled());
        }
    }

    public record AdminAccountResponse(Long adminAccountId, String username, String name, String roleName,
                                       String phone, Boolean enabled) {
        static AdminAccountResponse from(AdminAccount account) {
            return new AdminAccountResponse(account.getId(), account.getUsername(), account.getName(),
                    account.getRoleName(), account.getPhone(), account.getEnabled());
        }
    }

    public record DepartmentResponse(Long departmentId, String name, String description, Boolean enabled) {
        static DepartmentResponse from(Department department) {
            return new DepartmentResponse(department.getId(), department.getName(), department.getDescription(),
                    department.getEnabled());
        }
    }

    public record DoctorResponse(Long doctorId, Long departmentId, String departmentName, String name,
                                 String title, String specialty, Boolean enabled) {
        static DoctorResponse from(Doctor doctor) {
            return new DoctorResponse(doctor.getId(), doctor.getDepartment().getId(), doctor.getDepartment().getName(),
                    doctor.getName(), doctor.getTitle(), doctor.getSpecialty(), doctor.getEnabled());
        }
    }

    public record ScheduleResponse(Long scheduleId, Long doctorId, String doctorName, Long departmentId,
                                   String departmentName, LocalDate scheduleDate, String timeSlot,
                                   Integer totalQuota, Integer leftQuota, Boolean enabled, LocalDateTime updatedAt) {
        static ScheduleResponse from(DoctorSchedule schedule) {
            Doctor doctor = schedule.getDoctor();
            Department department = doctor.getDepartment();
            return new ScheduleResponse(schedule.getId(), doctor.getId(), doctor.getName(), department.getId(),
                    department.getName(), schedule.getScheduleDate(), schedule.getTimeSlot(), schedule.getTotalQuota(),
                    schedule.getLeftQuota(), schedule.getEnabled(), schedule.getUpdatedAt());
        }
    }

    public record ExamItemResponse(Long itemId, String name, String category, String description,
                                   String bodyPart, BigDecimal price, Boolean enabled) {
        static ExamItemResponse from(ExamItem item) {
            return new ExamItemResponse(item.getId(), item.getName(), item.getCategory(), item.getDescription(),
                    item.getBodyPart(), item.getPrice(), item.getEnabled());
        }
    }

    public record LabItemResponse(Long itemId, String name, String category, String description,
                                  String sampleType, BigDecimal price, Boolean enabled) {
        static LabItemResponse from(LabItem item) {
            return new LabItemResponse(item.getId(), item.getName(), item.getCategory(), item.getDescription(),
                    item.getSampleType(), item.getPrice(), item.getEnabled());
        }
    }
    public record DrugResponse(Long drugId, String drugName, String specification, Integer stockQuantity,
                               Integer warningThreshold, Boolean enabled, LocalDateTime updatedAt) {
        static DrugResponse from(PharmacyInventory inventory) {
            return new DrugResponse(inventory.getId(), inventory.getDrugName(), inventory.getSpecification(),
                    inventory.getStockQuantity(), inventory.getWarningThreshold(), inventory.getEnabled(),
                    inventory.getUpdatedAt());
        }
    }

    public record AiCallLogResponse(Long id, String scene, String model, Boolean modelUsed, Boolean mockUsed,
                                    Boolean ragUsed, String requestSummary, String responseSummary,
                                    String errorMessage, Long durationMillis, LocalDateTime createdAt) {
        static AiCallLogResponse from(AiCallLog log) {
            return new AiCallLogResponse(log.getId(), log.getScene(), log.getModel(), log.getModelUsed(),
                    log.getMockUsed(), log.getRagUsed(), log.getRequestSummary(), log.getResponseSummary(),
                    log.getErrorMessage(), log.getDurationMillis(), log.getCreatedAt());
        }
    }

    public record AiPromptTemplateResponse(Long id, String scene, String name, String templateContent,
                                           String version, Boolean enabled, LocalDateTime updatedAt) {
        static AiPromptTemplateResponse from(AiPromptTemplate template) {
            return new AiPromptTemplateResponse(template.getId(), template.getScene(), template.getName(),
                    template.getTemplateContent(), template.getVersion(), template.getEnabled(),
                    template.getUpdatedAt());
        }
    }

    public record DiseaseRuleResponse(Long id, String diseaseName, String aliases, String departmentName,
                                      String symptomKeywords, String riskLevel, String dietAdvice,
                                      String lifestyleAdvice, String exerciseAdvice, String medicationNotes,
                                      String followUpReminder, Boolean enabled, LocalDateTime updatedAt) {
        static DiseaseRuleResponse from(DiseaseRule rule) {
            return new DiseaseRuleResponse(rule.getId(), rule.getDiseaseName(), rule.getAliases(),
                    rule.getDepartmentName(), rule.getSymptomKeywords(), rule.getRiskLevel(), rule.getDietAdvice(),
                    rule.getLifestyleAdvice(), rule.getExerciseAdvice(), rule.getMedicationNotes(),
                    rule.getFollowUpReminder(), rule.getEnabled(), rule.getUpdatedAt());
        }
    }

    public record ClinicalIndicatorRuleResponse(Long id, String resultType, String itemName, String indicatorName,
                                                String normalRange, String abnormalKeywords, String riskLevel,
                                                String explanation, String suggestion, Boolean enabled,
                                                LocalDateTime updatedAt) {
        static ClinicalIndicatorRuleResponse from(ClinicalIndicatorRule rule) {
            return new ClinicalIndicatorRuleResponse(rule.getId(), rule.getResultType(), rule.getItemName(),
                    rule.getIndicatorName(), rule.getNormalRange(), rule.getAbnormalKeywords(), rule.getRiskLevel(),
                    rule.getExplanation(), rule.getSuggestion(), rule.getEnabled(), rule.getUpdatedAt());
        }
    }

    public record AiConfigSaveRequest(AiRagConfigRequest rag, AiLlmConfigRequest llm,
                                      AiEmbeddingConfigRequest embedding, AiChromaConfigRequest chroma) {
        AiProviderConfigSaveCommand toCommand() {
            return new AiProviderConfigSaveCommand(
                    rag == null ? null : rag.toCommand(),
                    llm == null ? null : llm.toCommand(),
                    embedding == null ? null : embedding.toCommand(),
                    chroma == null ? null : chroma.toCommand()
            );
        }
    }

    public record AiRagConfigRequest(Boolean enabled, Boolean syncOnStartup, Integer topK) {
        RagCommand toCommand() {
            return new RagCommand(enabled, syncOnStartup, topK);
        }
    }

    public record AiLlmConfigRequest(Boolean enabled, String baseUrl, String apiKey, String model,
                                     Integer timeoutSeconds) {
        LlmCommand toCommand() {
            return new LlmCommand(enabled, baseUrl, apiKey, model, timeoutSeconds);
        }
    }

    public record AiEmbeddingConfigRequest(String baseUrl, String apiKey, String model, Integer timeoutSeconds) {
        EmbeddingCommand toCommand() {
            return new EmbeddingCommand(baseUrl, apiKey, model, timeoutSeconds);
        }
    }

    public record AiChromaConfigRequest(String baseUrl, String collectionName) {
        ChromaCommand toCommand() {
            return new ChromaCommand(baseUrl, collectionName);
        }
    }

    public record AiConfigResponse(RagConfig rag, LlmConfig llm, EmbeddingConfig embedding, ChromaConfig chroma,
                                   boolean ragPersisted, boolean llmPersisted, boolean embeddingPersisted,
                                   boolean chromaPersisted) {
        static AiConfigResponse from(EffectiveAiConfig effectiveConfig) {
            AiRagProperties properties = effectiveConfig.properties();
            AiRagProperties.Rag rag = properties.getRag();
            AiRagProperties.Llm llm = properties.getLlm();
            AiRagProperties.Embedding embedding = properties.getEmbedding();
            AiRagProperties.Chroma chroma = properties.getChroma();
            return new AiConfigResponse(
                    new RagConfig(rag.isEnabled(), rag.isSyncOnStartup(), rag.getTopK()),
                    new LlmConfig(llm.isEnabled(), llm.getBaseUrl(), maskKey(llm.getApiKey()), llm.getModel(),
                            llm.getTimeoutSeconds()),
                    new EmbeddingConfig(embedding.getBaseUrl(), maskKey(embedding.getApiKey()), embedding.getModel(),
                            embedding.getTimeoutSeconds()),
                    new ChromaConfig(chroma.getBaseUrl(), chroma.getCollectionName()),
                    effectiveConfig.ragPersisted(),
                    effectiveConfig.llmPersisted(),
                    effectiveConfig.embeddingPersisted(),
                    effectiveConfig.chromaPersisted()
            );
        }

        private static String maskKey(String apiKey) {
            if (apiKey == null || apiKey.isBlank()) {
                return "";
            }
            if (apiKey.length() <= 8) {
                return "********";
            }
            return apiKey.substring(0, 4) + "****" + apiKey.substring(apiKey.length() - 4);
        }
    }

    public record RagConfig(boolean enabled, boolean syncOnStartup, int topK) {
    }

    public record LlmConfig(boolean enabled, String baseUrl, String apiKeyMasked, String model, int timeoutSeconds) {
    }

    public record EmbeddingConfig(String baseUrl, String apiKeyMasked, String model, int timeoutSeconds) {
    }

    public record ChromaConfig(String baseUrl, String collectionName) {
    }
}
