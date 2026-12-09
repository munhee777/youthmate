import { useState, type FormEvent } from 'react'
import { useSidoList, useSigunguList } from '@/api/regions'
import type { ApplicationStatus, PolicyCategory } from '@/api/types'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import { APPLICATION_STATUS_LABEL, CATEGORY, CATEGORY_ORDER } from './format'

export interface FilterValues {
  keyword: string
  sido: string
  sigungu: string
  statuses: ApplicationStatus[]
  categories: PolicyCategory[]
}

// Radix Select는 빈 문자열 값을 쓸 수 없어 "전체"를 별도 값으로 둔다
const ALL = 'ALL'
const STATUSES: ApplicationStatus[] = ['OPEN', 'UPCOMING', 'TO_BE_ANNOUNCED', 'CLOSED']

interface Props {
  values: FilterValues
  onChange: (values: FilterValues) => void
  placeholder?: string
}

export function PolicyFilters({ values, onChange, placeholder = '정책 이름이나 내용으로 검색' }: Props) {
  const [keyword, setKeyword] = useState(values.keyword)
  const sidoList = useSidoList()
  const sigunguList = useSigunguList(values.sido || undefined)

  const submitKeyword = (event: FormEvent) => {
    event.preventDefault()
    onChange({ ...values, keyword: keyword.trim() })
  }

  return (
    <div className="space-y-3">
      <form onSubmit={submitKeyword} className="flex gap-2">
        <Input
          value={keyword}
          onChange={(e) => setKeyword(e.target.value)}
          placeholder={placeholder}
          maxLength={100}
          aria-label="검색어"
        />
        <Button type="submit">검색</Button>
      </form>

      <ToggleGroup
        type="multiple"
        variant="outline"
        value={values.categories}
        onValueChange={(v) => onChange({ ...values, categories: v as PolicyCategory[] })}
        aria-label="분야"
        className="flex-wrap"
      >
        {CATEGORY_ORDER.map((c) => (
          <ToggleGroupItem key={c} value={c} className="h-10 gap-1.5 pr-4 pl-2">
            <img src={CATEGORY[c].icon} alt="" className="size-6" />
            {CATEGORY[c].label}
          </ToggleGroupItem>
        ))}
      </ToggleGroup>

      <div className="flex flex-wrap items-center gap-2">
        <Select
          value={values.sido || ALL}
          onValueChange={(v) => onChange({ ...values, sido: v === ALL ? '' : v, sigungu: '' })}
        >
          <SelectTrigger className="w-36" aria-label="시·도">
            <SelectValue placeholder="시·도" />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL}>전국 전체</SelectItem>
            {sidoList.data?.map((r) => (
              <SelectItem key={r.code} value={r.code}>
                {r.name}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>

        <Select
          value={values.sigungu || ALL}
          onValueChange={(v) => onChange({ ...values, sigungu: v === ALL ? '' : v })}
          disabled={!values.sido || !sigunguList.data?.length}
        >
          <SelectTrigger className="w-36" aria-label="시·군·구">
            <SelectValue placeholder="시·군·구" />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL}>시·군·구 전체</SelectItem>
            {sigunguList.data?.map((r) => (
              <SelectItem key={r.code} value={r.code}>
                {r.name}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>

        <ToggleGroup
          type="multiple"
          variant="outline"
          value={values.statuses}
          onValueChange={(v) => onChange({ ...values, statuses: v as ApplicationStatus[] })}
          aria-label="모집 상태"
        >
          {STATUSES.map((s) => (
            <ToggleGroupItem key={s} value={s}>
              {APPLICATION_STATUS_LABEL[s]}
            </ToggleGroupItem>
          ))}
        </ToggleGroup>
      </div>
    </div>
  )
}
