export type ApplicationStatus = 'OPEN' | 'UPCOMING' | 'TO_BE_ANNOUNCED' | 'CLOSED'
export type PolicyCategory = 'JOB' | 'HOUSING' | 'EDUCATION' | 'WELFARE_CULTURE' | 'PARTICIPATION'
export type RegionScope = 'NATIONWIDE' | 'INCLUDED_REGIONS' | 'EXCLUDED_REGIONS' | 'UNSPECIFIED'
export type ApplicationPeriodType = 'FIXED_PERIOD' | 'ALWAYS_OPEN' | 'TO_BE_ANNOUNCED' | 'CLOSED'
export type LogicalOperator = 'AND' | 'OR'
export type ComparisonOperator = 'EQ' | 'GTE' | 'LTE' | 'BETWEEN' | 'IN'
export type EligibilityAttribute =
  | 'AGE'
  | 'EMPLOYMENT_STATUS'
  | 'EDUCATION_LEVEL'
  | 'MARITAL_STATUS'
  | 'GENDER'
  | 'SPECIAL_TARGET'
  | 'PERSONAL_ANNUAL_INCOME'
  | 'HOUSEHOLD_ANNUAL_INCOME'
  | 'HOUSEHOLD_SIZE'
  | 'OTHER'
export type SourceCode =
  | 'YOUTH_CENTER'
  | 'GOV24'
  | 'BOKJIRO'
  | 'WORK24'
  | 'HOUSING_FUND'
  | 'LOCAL_GOVERNMENT'
  | 'MANUAL'

export interface Region {
  code: string
  name: string
}

export interface PolicySummary {
  id: number
  title: string
  agencyName: string | null
  regionScope: RegionScope
  regionNames: string[]
  categories: PolicyCategory[]
  applicationStatus: ApplicationStatus
  applicationStartDate: string | null
  applicationEndDate: string | null
  businessEndDate: string | null
}

// myResult: 규칙 엔진의 내 판정. 프로필이 없으면 null
export interface AiSearchItem extends PolicySummary {
  myResult: AssessmentStatus | null
  openToAll: boolean
}

export interface PolicyPage {
  items: PolicySummary[]
  page: number
  size: number
  totalCount: number
}

export interface RuleGroup {
  type: 'GROUP'
  operator: LogicalOperator
  items: RuleNode[]
}

export interface RuleCondition {
  type: 'CONDITION'
  id: number
  attribute: EligibilityAttribute
  operator: ComparisonOperator | null
  value: number | null
  valueUpper: number | null
  values: string[]
  referenceDateRule: string | null
  referenceDate: string | null
  sourceExcerpt: string | null
  manualReviewRequired: boolean
}

export type RuleNode = RuleGroup | RuleCondition

export interface PolicySource {
  sourceCode: SourceCode
  sourceUrl: string | null
  lastCheckedAt: string | null
  primarySource: boolean
  ageConflict: boolean
  periodConflict: boolean
}

export interface PolicyDetail {
  id: number
  versionNo: number
  title: string
  description: string | null
  supportContent: string | null
  agencyName: string | null
  categories: PolicyCategory[]
  regionScope: RegionScope
  regions: Region[]
  applicationPeriodType: ApplicationPeriodType | null
  applicationStatus: ApplicationStatus
  applicationStartDate: string | null
  applicationEndDate: string | null
  // 상시 모집일 때만 있다
  businessEndDate: string | null
  applicationMethod: string | null
  // 홈이 아닌 신청 주소
  applicationUrl: string | null
  // 신청 주소가 사이트 홈뿐일 때
  siteUrl: string | null
  // 이 정책과 관련된 공고·안내 화면
  noticeUrl: string | null
  sources: PolicySource[]
  eligibility: RuleGroup | null
}

export interface CategoryCount {
  category: PolicyCategory
  count: number
  openCount: number
}

export interface TokenResponse {
  accessToken: string
  tokenType: string
  expiresIn: number
}

export interface MessageResponse {
  message: string
}

export interface Me {
  id: number
  email: string | null
  profileCompleted: boolean
}

export type EmploymentStatus = 'EMPLOYED' | 'JOB_SEEKING' | 'STUDENT' | 'SELF_EMPLOYED' | 'OTHER' | 'UNKNOWN'
export type EducationLevel =
  | 'BELOW_HIGH_SCHOOL'
  | 'HIGH_SCHOOL_ENROLLED'
  | 'HIGH_SCHOOL_GRADUATING'
  | 'HIGH_SCHOOL_GRADUATE'
  | 'UNIVERSITY_ENROLLED'
  | 'UNIVERSITY_GRADUATING'
  | 'UNIVERSITY_GRADUATE'
  | 'GRADUATE_SCHOOL'
  | 'OTHER'
export type Marriage = 'SINGLE' | 'MARRIED' | 'OTHER'
export type Gender = 'MALE' | 'FEMALE'
export type EmploymentExtra = 'FREELANCER' | 'DAILY_WORKER' | 'SHORT_TERM_WORKER' | 'FOUNDER' | 'FARMER'
export type SpecialTarget = 'SME_EMPLOYEE' | 'SOLDIER'
export type ProfileInputStatus = 'NOT_ANSWERED' | 'PROVIDED' | 'UNKNOWN' | 'DECLINED'

export interface IncomeAnswer {
  status: ProfileInputStatus
  annualGrossIncome: number | null
  referenceYear: number | null
}

export interface SizeAnswer {
  status: ProfileInputStatus
  size: number | null
}

export interface EducationAnswer {
  status: ProfileInputStatus
  level: EducationLevel | null
}

export interface MarriageAnswer {
  status: ProfileInputStatus
  value: Marriage | null
}

export interface GenderAnswer {
  status: ProfileInputStatus
  value: Gender | null
}

export interface EmploymentExtrasAnswer {
  status: ProfileInputStatus
  values: EmploymentExtra[]
}

export interface SpecialTargetsAnswer {
  status: ProfileInputStatus
  values: SpecialTarget[]
}

interface ProfileFields {
  employmentStatus: EmploymentStatus
  personalIncome: IncomeAnswer
  householdIncome: IncomeAnswer
  householdSize: SizeAnswer
  education: EducationAnswer
  marriage: MarriageAnswer
  gender: GenderAnswer
  employmentExtras: EmploymentExtrasAnswer
  specialTargets: SpecialTargetsAnswer
}

export interface Profile extends ProfileFields {
  dateOfBirth: string
  residenceRegion: { code: string; sidoName: string; sigunguName: string }
  profileRevision: number
  updatedAt: string
}

export interface ProfileRequest extends ProfileFields {
  dateOfBirth: string
  residenceRegionCode: string
}

export type AssessmentStatus = 'ELIGIBLE' | 'NEEDS_REVIEW' | 'INELIGIBLE'
export type ConditionResult = 'SATISFIED' | 'FAILED' | 'UNKNOWN' | 'MANUAL_REVIEW'
export type ReasonCode =
  | 'MATCHED'
  | 'BELOW_MIN'
  | 'ABOVE_MAX'
  | 'NOT_EQUAL'
  | 'NOT_ALLOWED_VALUE'
  | 'PROFILE_VALUE_MISSING'
  | 'PROFILE_INCOME_OUTDATED'
  | 'REFERENCE_DATE_UNSPECIFIED'
  | 'REFERENCE_DATE_MISSING'
  | 'AGE_NEAR_BOUNDARY'
  | 'SOURCE_CONFLICT'
  | 'MANUAL_REVIEW_REQUIRED'
  | 'REGION_NOT_TARGETED'
  | 'REGION_EXCLUDED'
  | 'REGION_SCOPE_UNSPECIFIED'
  | 'RULES_NOT_REGISTERED'

export interface EligibilitySummary {
  policyId: number
  title: string
  applicationStatus: ApplicationStatus
  applicationEndDate: string | null
  result: AssessmentStatus
  openToAll: boolean
}

export interface MyPolicyResult {
  policyId: number
  result: AssessmentStatus
  openToAll: boolean
}

export interface EligibilityPage {
  items: EligibilitySummary[]
  counts: Record<AssessmentStatus, number>
  page: number
  size: number
  totalCount: number
}

export interface Outcome {
  result: ConditionResult
  reason: ReasonCode
}

export type QuestionKind = 'CONDITION' | 'EXCLUSION' | 'NOT_ASKABLE' | 'SENSITIVE'
export type ConditionAnswer = 'APPLIES' | 'NOT_APPLIES' | 'UNSURE'
export type SelfCheck = 'ALL_CONFIRMED' | 'SOME_DENIED'

// questionKind·exclusion·userAnswer·displayText·sourceText는 판정이 확인 필요일 때 원문 조건(OTHER)에만 있다
export interface ConditionOutcome extends Outcome {
  conditionId: number
  questionKind: QuestionKind | null
  // true면 "해당 안 됨"이 충족 쪽인 제외 대상 조건
  exclusion: boolean | null
  userAnswer: ConditionAnswer | null
  // 질문으로 보이는 문장(AI로 다듬은 결과, 없으면 규칙 정리). 원문은 sourceText
  displayText?: string | null
  sourceText?: string | null
}

export interface Eligibility {
  policyId: number
  title: string
  result: AssessmentStatus
  openToAll: boolean
  region: Outcome
  rulesReason: ReasonCode | null
  conditions: ConditionOutcome[]
  profileRevision: number
  evaluatedAt: string
  selfCheck: SelfCheck | null
}

export interface PolicyActivity {
  saved: boolean
  activeApplicationId: number | null
}

export interface SavedPolicy {
  id: number
  title: string
  agencyName: string | null
  regionScope: RegionScope
  regionNames: string[]
  applicationStatus: ApplicationStatus
  applicationStartDate: string | null
  applicationEndDate: string | null
  businessEndDate: string | null
  archived: boolean
  savedAt: string
}

export interface SavedPolicyPage {
  items: SavedPolicy[]
  page: number
  size: number
  totalCount: number
}

export type ApplicationProgress = 'PREPARING' | 'SUBMITTED' | 'APPROVED' | 'REJECTED' | 'WITHDRAWN'

export interface ApplicationRow {
  id: number
  policyId: number
  policyVersionId: number
  title: string
  agencyName: string | null
  // 홈이 아닌 신청 주소
  applicationUrl: string | null
  // 신청 주소가 사이트 홈뿐일 때
  siteUrl: string | null
  // 이 정책과 관련된 공고·안내 화면
  noticeUrl: string | null
  applicationStatus: ApplicationStatus
  applicationStartDate: string | null
  applicationEndDate: string | null
  archived: boolean
  status: ApplicationProgress
  submittedAt: string | null
  createdAt: string
  updatedAt: string
}

export interface ApplicationDetail {
  application: ApplicationRow
  history: { previousStatus: ApplicationProgress | null; newStatus: ApplicationProgress; changedAt: string }[]
}

export interface ApplicationPage {
  items: ApplicationRow[]
  page: number
  size: number
  totalCount: number
}

export interface ChecklistItem {
  id: number
  itemType: 'DOCUMENT' | 'PROCEDURE'
  title: string
  description: string | null
  required: boolean
  completedAt: string | null
}

export interface Checklist {
  completedCount: number
  totalCount: number
  items: ChecklistItem[]
}

export type DraftQuestionType = 'MOTIVATION' | 'INTRODUCTION' | 'PLAN' | 'CUSTOM'

export interface DraftItem {
  id: number
  questionType: DraftQuestionType
  question: string
  charLimit: number | null
  aiDraft: string | null
  answer: string
  model: string | null
  generatedAt: string | null
}

export interface Drafts {
  note: string | null
  editable: boolean
  remainingToday: number
  profileMissing: boolean
  aiConsent: boolean
  aiInput: { label: string; value: string }[]
  items: DraftItem[]
}
