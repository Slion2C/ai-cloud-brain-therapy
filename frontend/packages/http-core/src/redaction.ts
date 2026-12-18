const MASK_PATIENT = '[患者信息已隐去]'
const MASK_PHONE = '[电话已隐去]'
const MASK_ID_CARD = '[身份证号已隐去]'
const MASK_EMAIL = '[邮箱已隐去]'
const MASK_TOKEN = '[令牌已隐去]'
const MASK_SECRET = '[已隐去]'
const MASK_ADDRESS = '[地址已隐去]'

const ID_CARD = /(?<![0-9A-Za-z])(?:\d{17}[0-9Xx]|\d{15})(?![0-9A-Za-z])/g
const MOBILE = /(?<!\d)(?:\+?86[- ]?)?1[3-9]\d[- ]?\d{4}[- ]?\d{4}(?!\d)/g
const LANDLINE = /(?<!\d)0\d{2,3}[- ]?\d{7,8}(?!\d)/g
const EMAIL = /[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/g
const JWT = /\beyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\b/g
const BEARER = /\b(?:Bearer|Token)\s+[A-Za-z0-9._~+/=-]{8,}/gi
const SENSITIVE_ASSIGNMENT = /("?(?:password|passwd|pwd|secret|token|access[-_]?token|refresh[-_]?token|api[-_]?key|authorization)"?\s*[:=]\s*"?)(?!\[)[^\s,;，；"'}\]\)]+/gi
const LABELLED_NAME = /(?:患者(?:姓名)?|病人(?:姓名)?|就诊人|姓名)\s*[：:]\s*(?=[\u4e00-\u9fffA-Za-z])[^\s，,；;。\n]{1,64}/g
const LABELLED_IDENTIFIER = /(?:患者编号|病历号|住院号|门诊号|就诊号|挂号号|检查号)\s*[：:]\s*[A-Za-z0-9][A-Za-z0-9_\-/]{0,63}/gi
const LABELLED_PERSONAL_VALUE = /(?:身份证(?:号码|号)?|证件(?:号码|号)?|护照号|银行卡号|手机号|手机号码|联系电话|联系方式)\s*[：:]\s*[^\s，,；;。\n]{1,120}/g
const LABELLED_ADDRESS = /(?:家庭住址|现住址|联系地址|住址|地址)\s*[：:]\s*[^\n，,；;]{1,120}/g

/** Redact direct identifiers and credential-like values from logs and error messages. */
export function redactSensitiveText(value: string): string {
  if (!value) return value
  return value
    .replace(ID_CARD, MASK_ID_CARD)
    .replace(MOBILE, MASK_PHONE)
    .replace(LANDLINE, MASK_PHONE)
    .replace(EMAIL, MASK_EMAIL)
    .replace(JWT, MASK_TOKEN)
    .replace(BEARER, MASK_TOKEN)
    .replace(SENSITIVE_ASSIGNMENT, `$1${MASK_SECRET}`)
    .replace(LABELLED_NAME, MASK_PATIENT)
    .replace(LABELLED_IDENTIFIER, MASK_PATIENT)
    .replace(LABELLED_PERSONAL_VALUE, MASK_PATIENT)
    .replace(LABELLED_ADDRESS, MASK_ADDRESS)
}

/** Never expose raw backend/network error payloads to UI or logs. */
export function sanitizeErrorMessage(error: unknown, fallback = '请求失败'): string {
  if (error instanceof Error && error.message) return redactSensitiveText(error.message)
  if (typeof error === 'string' && error.trim()) return redactSensitiveText(error.trim())
  return fallback
}
