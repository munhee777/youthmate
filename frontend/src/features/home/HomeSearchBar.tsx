import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { SearchIcon } from 'lucide-react'
import { useMyRegion } from '@/api/profile'
import { useSidoList } from '@/api/regions'
import { Button } from '@/components/ui/button'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'

const ALL = 'ALL'
const MINE = 'MINE'

// 지역·모집 상태·검색어를 한 줄로 받아 목록 화면으로 넘긴다
export function HomeSearchBar() {
  const navigate = useNavigate()
  const sidoList = useSidoList()
  const myRegion = useMyRegion()
  // 고르기 전에는 프로필이 있으면 내 지역, 없으면 전국
  const [picked, setPicked] = useState<string | null>(null)
  const sido = picked ?? (myRegion ? MINE : ALL)
  const [status, setStatus] = useState('OPEN')
  const [keyword, setKeyword] = useState('')

  const submit = (event: FormEvent) => {
    event.preventDefault()
    const params = new URLSearchParams()
    if (keyword.trim()) params.set('keyword', keyword.trim())
    if (sido === MINE && myRegion) {
      params.set('sido', myRegion.sido)
      params.set('sigungu', myRegion.sigungu)
    } else if (sido !== ALL) params.set('sido', sido)
    // 목록이 다시 내 지역으로 채우지 않게, 전국을 직접 고른 것을 남긴다
    else if (myRegion) params.set('region', 'all')
    if (status !== ALL) params.set('status', status)
    // 목록은 마감을 기본으로 숨기므로, 전체를 직접 고르면 마감까지 보여 준다
    else params.set('closed', '1')
    navigate(`/policies?${params}`)
  }

  // 칩용 입체 스타일을 지우고 한 줄 막대의 칸으로 쓴다
  const segment =
    'h-12 w-full rounded-none! border-0! bg-transparent shadow-none! hover:bg-accent active:translate-0! data-[size=default]:h-12'

  return (
    <form
      onSubmit={submit}
      className="raised grid grid-cols-2 overflow-hidden rounded-[20px] bg-card md:grid-cols-[10rem_9rem_1fr_auto]"
    >
      <div className="border-r border-b border-border md:border-b-0">
      <Select value={sido} onValueChange={setPicked}>
        <SelectTrigger className={segment} aria-label="지역">
          <SelectValue />
        </SelectTrigger>
        <SelectContent>
          {myRegion && <SelectItem value={MINE}>내 지역 ({myRegion.sigunguName})</SelectItem>}
          <SelectItem value={ALL}>전국 어디든</SelectItem>
          {sidoList.data?.map((r) => (
            <SelectItem key={r.code} value={r.code}>
              {r.name}
            </SelectItem>
          ))}
        </SelectContent>
      </Select>
      </div>
      <div className="border-b border-border md:border-r md:border-b-0">
      <Select value={status} onValueChange={setStatus}>
        <SelectTrigger className={segment} aria-label="모집 상태">
          <SelectValue />
        </SelectTrigger>
        <SelectContent>
          <SelectItem value="OPEN">지금 모집 중</SelectItem>
          <SelectItem value="UPCOMING">모집 예정</SelectItem>
          <SelectItem value="TO_BE_ANNOUNCED">기간 미정</SelectItem>
          <SelectItem value={ALL}>상태 전체</SelectItem>
        </SelectContent>
      </Select>
      </div>
      <label className="col-span-2 flex items-center gap-2 px-4 md:col-span-1">
        <SearchIcon className="size-4 shrink-0 text-muted-foreground" />
        <input
          value={keyword}
          onChange={(e) => setKeyword(e.target.value)}
          placeholder="정책 이름이나 내용으로 검색"
          maxLength={100}
          className="h-12 w-full bg-transparent text-base outline-none placeholder:text-muted-foreground"
        />
      </label>
      <div className="col-span-2 p-2 md:col-span-1">
        <Button type="submit" className="h-11 w-full px-7">
          검색
        </Button>
      </div>
    </form>
  )
}
