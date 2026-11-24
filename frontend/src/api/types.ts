export type ApplicationStatus = 'OPEN' | 'UPCOMING' | 'CLOSED'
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
  applicationMethod: string | null
  applicationUrl: string | null
  sources: PolicySource[]
  eligibility: RuleGroup | null
}

export interface CategoryCount {
  category: PolicyCategory
  count: number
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

interface ProfileFields {
  employmentStatus: EmploymentStatus
  personalIncome: IncomeAnswer
  householdIncome: IncomeAnswer
  householdSize: SizeAnswer
  education: EducationAnswer
  marriage: MarriageAnswer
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
