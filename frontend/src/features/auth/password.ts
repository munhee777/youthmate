// 서버 PasswordPolicy 정규식을 사용자가 고칠 수 있는 단위로 나눈 것
export const PASSWORD_RULES = [
  { label: '8~20자', test: (v: string) => v.length >= 8 && v.length <= 20 },
  { label: '영문·숫자·특수문자 모두 포함', test: (v: string) => /[A-Za-z]/.test(v) && /\d/.test(v) && /[^A-Za-z\d]/.test(v) },
  { label: '한글·공백 없이', test: (v: string) => v.length > 0 && /^[\x21-\x7E]+$/.test(v) },
]

export const isValidPassword = (v: string) => PASSWORD_RULES.every((rule) => rule.test(v))
