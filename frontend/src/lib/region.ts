export interface Region {
  code: 'AU' | 'IN'
  label: string
  flag: string
  platforms: { name: string; label: string }[]
}

export const REGIONS: Region[] = [
  {
    code: 'AU',
    label: 'Australia',
    flag: '🇦🇺',
    platforms: [
      { name: 'netflix', label: 'Netflix' },
      { name: 'primevideo', label: 'Prime Video' },
      { name: 'disneyplus', label: 'Disney+' },
      { name: 'stan', label: 'Stan' },
      { name: 'binge', label: 'Binge' },
      { name: 'paramountplus', label: 'Paramount+' },
      { name: 'appletv', label: 'Apple TV+' },
    ],
  },
  {
    code: 'IN',
    label: 'India',
    flag: '🇮🇳',
    platforms: [
      { name: 'netflix', label: 'Netflix' },
      { name: 'primevideo', label: 'Prime Video' },
      { name: 'jiohotstar', label: 'JioHotstar' },
      { name: 'sonyliv', label: 'SonyLIV' },
      { name: 'zee5', label: 'ZEE5' },
    ],
  },
]

const STORAGE_KEY = 'ott_region'

/** Australia unless India has been chosen. */
export function getRegion(): Region {
  let saved: string | null = null
  try {
    saved = localStorage.getItem(STORAGE_KEY)
  } catch {
    /* storage unavailable */
  }
  return REGIONS.find((r) => r.code === saved) ?? REGIONS[0]
}

export function saveRegion(region: Region) {
  try {
    localStorage.setItem(STORAGE_KEY, region.code)
  } catch {
    /* storage unavailable */
  }
}
