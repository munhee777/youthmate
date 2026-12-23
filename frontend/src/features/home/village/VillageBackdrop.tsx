import { useEffect, useRef, type RefObject } from 'react'
import type { Village } from './scene'

interface Props {
  /** 스크롤에 따라 바뀌는 현재 지점. 리렌더 없이 장면에 넘기려고 ref로 받는다 */
  stopRef: RefObject<number>
  active: boolean
}

// three.js는 무거워서 메인 화면에 들어올 때만 따로 내려받는다
export function VillageBackdrop({ stopRef, active }: Props) {
  const canvasRef = useRef<HTMLCanvasElement>(null)
  const villageRef = useRef<Village | null>(null)

  useEffect(() => {
    let disposed = false
    import('./scene').then(({ createVillage }) => {
      if (disposed || !canvasRef.current) return
      villageRef.current = createVillage(canvasRef.current, {
        getStop: () => stopRef.current,
        lowPower: window.matchMedia('(max-width: 767px)').matches,
        reducedMotion: window.matchMedia('(prefers-reduced-motion: reduce)').matches,
      })
      canvasRef.current.dataset.ready = 'true'
    }).catch(() => {
      // WebGL을 못 쓰는 기기에서는 하늘 배경만 보여 준다
    })
    return () => {
      disposed = true
      villageRef.current?.dispose()
      villageRef.current = null
    }
  }, [stopRef])

  useEffect(() => {
    villageRef.current?.setActive(active)
  }, [active])

  return (
    <div aria-hidden className="absolute inset-0 bg-[linear-gradient(180deg,#5d9bff_0%,#9cc4ff_38%,#d6e6ff_70%,#e4eeff_100%)]">
      <canvas ref={canvasRef} className="size-full opacity-0 transition-opacity duration-700 data-[ready=true]:opacity-100" />
    </div>
  )
}
