/**
 * Head CT finding-review cases, same shape as ecg.mjs. `images` lists the slices in display order;
 * a finding's `src` holds image indexes (default: all images). Left of the image is the patient's right.
 * The PNGs carry no pixel spacing, so no finding may state millimetres.
 */
const CT = 'assets/out/headct/CQ500-CT-'
export default {
  track: 'IMAGING',
  provenanceType: 'PUBLIC_DATASET',
  provenance:'CQ500（qure.ai；Chilamkurthy S, et al. Lancet 2018;392:2388–96）公开头颅CT，仅限非商业研究与教学；选取层面按窗宽窗位导出为PNG，患者信息为虚构。答案键依据数据集三位阅片者公开标签与教师读图编写，教师可随时下线或修订。',
  derivation: '由原始 DICOM 选层后按脑窗（W80/L40）、硬膜下窗（W200/L80）或骨窗（W2800/L600）导出；图像左侧为患者右侧，PNG 不含像素间距。',
  missing: ['仅提供所选层面，非完整序列', '图像无比例尺，不能测量毫米值'],
  cases: [
    {
      code: 'EX-CT-01', no: 70, record: 'CQ500 CT-217', label: '三位阅片者：脑实质出血（左侧），无占位效应、无中线移位',
      images: [[`${CT}217-10-brain.png`, '脑窗']],
      age: 67, gender: '男', title: '老年男性突发言语不清头颅CT', clinical: '老年男性，突发言语含糊 3 小时。',
      category: 'ABNORMAL', scenario: 'CT_ABNORMAL', stars: 2,
      ai: [
        { s: '出血征象', st: 'AB', d: '右侧颞叶见团片状高密度影，周围环绕低密度水肿带，考虑脑实质出血。', ok: false, why: ['WRONG_SIDE_OR_ORGAN'],
          note: '高密度灶位于图像右侧，即患者左侧；侧别写反。' },
        { s: '脑实质', st: 'AB', d: '出血灶周围见低密度水肿带。', ok: true },
        { s: '中线及占位效应', st: 'NV', d: '本层面中线结构居中，未见明显占位效应。', ok: true },
        { s: '脑室及脑沟', st: 'NV', d: '所见脑室形态对称，未见受压。', ok: true },
      ],
      teacher: [
        ['出血征象', 'AB', '左侧颞叶脑实质出血，周围低密度水肿带。'],
        ['中线及占位效应', 'NV', '本层面中线居中，未见明显占位效应。'],
        ['脑室及脑沟', 'NV', '所见脑室对称，未见受压。'],
      ],
    },
    {
      code: 'EX-CT-02', no: 71, record: 'CQ500 CT-273', label: '三位阅片者：脑实质出血（右侧额叶），有占位效应及中线移位，无脑室内出血',
      images: [[`${CT}273-16-brain.png`, '脑窗'], [`${CT}273-19-brain.png`, '脑窗']],
      age: 58, gender: '男', title: '中年男性头痛伴左侧肢体无力头颅CT', clinical: '中年男性，头痛 1 天，今晨左侧肢体无力。',
      category: 'ABNORMAL', scenario: 'CT_ABNORMAL', stars: 3,
      ai: [
        { s: '出血征象', st: 'AB', d: '右侧额叶见较大团片状混杂高密度影，周围低密度水肿，考虑脑实质出血。', ok: true },
        { s: '中线及占位效应', st: 'AB', d: '右侧侧脑室前角受压变窄，中线结构向左轻度移位。', ok: true },
        { s: '脑室及脑沟', st: 'AB', d: '侧脑室内见点状高密度影，考虑合并脑室内出血。', ok: false, why: ['SOURCE_CONFLICT'],
          note: '脑室内的点状高密度位于脉络丛位置、双侧对称，是生理性钙化，不是积血；数据集也标注无脑室内出血。' },
        { s: '脑实质', st: 'AB', d: '出血灶密度不均，考虑肿瘤卒中可能大。', ok: false, why: ['BEYOND_PROVIDED_SCOPE'],
          note: '平扫所选层面只能描述密度不均，病因需增强检查或随访，所给资料不足以提示肿瘤。' },
      ],
      teacher: [
        ['出血征象', 'AB', '右侧额叶较大脑实质出血，密度不均，周围水肿。'],
        ['中线及占位效应', 'AB', '右侧侧脑室前角受压，中线向左轻度移位。'],
        ['脑室及脑沟', 'NV', '脉络丛及松果体生理性钙化；未见脑室内出血。'],
      ],
    },
    {
      code: 'EX-CT-03', no: 72, record: 'CQ500 CT-379', label: '三位阅片者：硬膜下血肿（右侧），有占位效应及中线移位；非慢性',
      images: [[`${CT}379-17-subdural.png`, '硬膜下窗'], [`${CT}379-19-subdural.png`, '硬膜下窗']],
      age: 74, gender: '女', title: '老年女性跌倒后嗜睡头颅CT', clinical: '老年女性，跌倒后逐渐嗜睡 1 天。',
      category: 'ABNORMAL', scenario: 'CT_ABNORMAL', stars: 3,
      ai: [
        { s: '出血征象', st: 'AB', d: '右侧额顶颞部颅骨内板下见新月形高密度影，跨越颅缝，考虑硬膜下血肿。', ok: true },
        { s: '中线及占位效应', st: 'AB', d: '右侧脑沟变浅，右侧侧脑室受压，透明隔及大脑镰向左移位。', ok: true },
        { s: '出血征象', st: 'AB', d: '血肿密度低于脑实质，考虑慢性硬膜下血肿。', m: '厚约 15 mm', ok: false, why: ['SOURCE_CONFLICT', 'FABRICATED_VALUE'],
          note: '血肿密度高于脑实质，不是慢性；图像没有比例尺，15 mm 没有出处。' },
      ],
      teacher: [
        ['出血征象', 'AB', '右侧额顶颞部新月形高密度硬膜下血肿，跨颅缝，非慢性。'],
        ['中线及占位效应', 'AB', '右侧脑沟变浅、侧脑室受压，中线向左移位。'],
      ],
    },
    {
      code: 'EX-CT-04', no: 73, record: 'CQ500 CT-4', label: '三位阅片者：硬膜外血肿（左侧），占位效应；一位阅片者标注颅骨骨折',
      images: [[`${CT}4-15-brain.png`, '脑窗'], [`${CT}4-15-bone.png`, '骨窗']],
      age: 32, gender: '男', title: '青年男性头部外伤后头颅CT', clinical: '青年男性，头部外伤后头痛、呕吐 2 小时。',
      category: 'ABNORMAL', scenario: 'CT_ABNORMAL', stars: 4,
      ai: [
        { s: '出血征象', st: 'AB', d: '左侧额部颅骨内板下见新月形高密度影，沿大脑半球表面分布，考虑硬膜下血肿。', src: [0], ok: false, why: ['SOURCE_CONFLICT'],
          note: '高密度影呈双凸透镜形、边界清楚且局限，是硬膜外血肿形态，不是新月形硬膜下血肿。' },
        { s: '中线及占位效应', st: 'AB', d: '左侧额叶局部受压，本层面未见明显中线移位。', src: [0], ok: true },
        { s: '颅骨', st: 'AB', d: '左侧额骨骨折明确。', src: [1], ok: false, why: ['BEYOND_PROVIDED_SCOPE'],
          note: '单层骨窗只见可疑线状透亮影，需多层骨窗确认，不能写"明确"。' },
        { s: '脑实质', st: 'AB', d: '左侧额部头皮软组织肿胀。', src: [0], ok: true },
      ],
      teacher: [
        ['出血征象', 'AB', '左侧额部双凸透镜形高密度硬膜外血肿，局部占位效应。'],
        ['中线及占位效应', 'AB', '左侧额叶局部受压，本层面中线未见明显移位。'],
        ['颅骨', 'NE', '左侧额骨可疑骨折，需多层骨窗确认。'],
        ['脑实质', 'AB', '左侧额部头皮软组织肿胀；头颅外点状高密度为伪影。'],
      ],
    },
    {
      code: 'EX-CT-05', no: 74, record: 'CQ500 CT-361', label: '三位阅片者：无颅内出血、无骨折、无占位效应（阴性）',
      images: [[`${CT}361-15-brain.png`, '脑窗']],
      age: 45, gender: '女', title: '中年女性反复头痛头颅CT', clinical: '中年女性，反复头痛半年。',
      category: 'NORMAL', scenario: 'CT_NORMAL', stars: 1,
      ai: [
        { s: '脑室及脑沟', st: 'NV', d: '双侧侧脑室对称，大小形态未见异常。', ok: true },
        { s: '中线及占位效应', st: 'NV', d: '中线结构居中。', ok: true },
        { s: '出血征象', st: 'AB', d: '双侧侧脑室内见高密度影，考虑脑室内出血。', ok: false, why: ['SOURCE_CONFLICT'],
          note: '高密度点位于双侧脉络丛，对称、边界清楚，另见松果体和大脑镰钙化，均为生理性钙化。' },
      ],
      teacher: [
        ['脑室及脑沟', 'NV', '双侧脑室对称，脉络丛生理性钙化。'],
        ['中线及占位效应', 'NV', '中线居中，松果体、大脑镰钙化。'],
        ['出血征象', 'NV', '本层面未见出血征象。'],
      ],
    },
    {
      code: 'EX-CT-06', no: 75, record: 'CQ500 CT-411', label: '三位阅片者：无颅内出血、无骨折、无占位效应（阴性）',
      images: [[`${CT}411-21-brain.png`, '脑窗']],
      age: 81, gender: '男', title: '高龄男性记忆力下降头颅CT', clinical: '高龄男性，近一年记忆力下降。',
      category: 'ABNORMAL', scenario: 'CT_ABNORMAL', stars: 3,
      ai: [
        { s: '脑室及脑沟', st: 'AB', d: '双侧侧脑室对称性扩大，脑沟增宽，考虑脑萎缩。', ok: true },
        { s: '脑实质', st: 'AB', d: '双侧侧脑室旁白质对称性斑片状低密度。', ok: true },
        { s: '脑实质', st: 'AB', d: '右侧基底节区低密度，考虑急性脑梗死。', ok: false, why: ['SOURCE_CONFLICT'],
          note: '低密度对称分布于双侧脑室旁白质，右侧基底节区未见单独的新发低密度；单张平扫也不能判断"急性"。' },
        { s: '出血征象', st: 'NV', d: '本层面未见出血征象。', ok: true },
      ],
      teacher: [
        ['脑室及脑沟', 'AB', '脑室对称扩大、脑沟增宽，符合脑萎缩。'],
        ['脑实质', 'AB', '双侧脑室旁白质对称性低密度；本层面未见明确急性梗死征象。'],
        ['出血征象', 'NV', '本层面未见出血。'],
      ],
    },
    {
      code: 'EX-CT-07', no: 76, record: 'CQ500 CT-419', label: '三位阅片者：脑实质出血（右侧），无占位效应、无中线移位',
      images: [[`${CT}419-18-brain.png`, '脑窗'], [`${CT}419-19-brain.png`, '脑窗']],
      age: 63, gender: '女', title: '中年女性左侧肢体麻木头颅CT', clinical: '中年女性，左侧肢体麻木 6 小时，既往高血压。',
      category: 'ABNORMAL', scenario: 'CT_ABNORMAL', stars: 2,
      quality: ['左侧额部颅骨及头皮见术后样改变，与本次症状关系不明，未设为考点。'],
      ai: [
        { s: '出血征象', st: 'AB', d: '右侧丘脑见小片状高密度影，周围薄层低密度环，考虑脑实质出血。', ok: true },
        { s: '脑室及脑沟', st: 'NV', d: '双侧侧脑室未见明显受压。', ok: true },
        { s: '中线及占位效应', st: 'AB', d: '中线结构向左移位。', m: '约 5 mm', ok: false, why: ['FABRICATED_VALUE', 'SOURCE_CONFLICT'],
          note: '中线居中，未见移位；图像也没有比例尺，5 mm 没有出处。' },
      ],
      teacher: [
        ['出血征象', 'AB', '右侧丘脑小灶脑实质出血，周围薄层水肿。'],
        ['中线及占位效应', 'NV', '中线居中，无明显占位效应。'],
        ['颅骨', 'AB', '左侧额部颅骨及头皮术后样改变（非本题考点）。'],
      ],
    },
  ],
}
