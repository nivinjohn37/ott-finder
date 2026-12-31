import { createContext, useContext, useState, type ReactNode } from 'react'
import { queryClient } from '@/lib/queryClient'
import { REGIONS, getRegion, saveRegion, type Region } from '@/lib/region'

interface RegionCtx {
  region: Region
  setRegion: (r: Region) => void
}

const RegionContext = createContext<RegionCtx | null>(null)

export function RegionProvider({ children }: { children: ReactNode }) {
  const [region, setRegionState] = useState<Region>(getRegion)

  function setRegion(r: Region) {
    if (r.code === region.code) return
    saveRegion(r)
    setRegionState(r)
    // Everything fetched so far is for the other country
    queryClient.resetQueries()
  }

  return (
    <RegionContext.Provider value={{ region, setRegion }}>
      {children}
    </RegionContext.Provider>
  )
}

export function useRegion() {
  const ctx = useContext(RegionContext)
  if (!ctx) throw new Error('useRegion must be used within RegionProvider')
  return ctx
}

export { REGIONS }
