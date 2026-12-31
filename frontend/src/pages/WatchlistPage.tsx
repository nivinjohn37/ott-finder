import { useRegion } from '@/context/RegionContext'
import { AnimatePresence, motion } from 'framer-motion'
import { Bookmark, Dice6, LayoutGrid, List, LogIn, Search, Tv, Upload, X } from 'lucide-react'
import { useState, useMemo, useEffect } from 'react'
import { useWatchlist } from '@/hooks/useWatchlist'
import { useAuth } from '@/context/AuthContext'
import { ListRow, PosterCard } from '@/components/watchlist/WatchlistItemViews'
import { useUserPreferences } from '@/hooks/useUser'
import type { WatchlistItem } from '@/types'
import { EmptyState } from '@/components/common/EmptyState'
import { ImportPanel } from '@/components/watchlist/ImportPanel'
import { Link } from 'react-router-dom'

type StatusFilter = 'all' | 'unwatched' | 'watched'
type TypeFilter = 'all' | 'movie' | 'tv'
type View = 'posters' | 'list' | 'platforms'
type Sort = 'added' | 'rating' | 'newest' | 'title'

const VIEWS = [
  { id: 'posters', label: 'Posters', icon: LayoutGrid },
  { id: 'list', label: 'List', icon: List },
  { id: 'platforms', label: 'By platform', icon: Tv },
] as const

const SORTS: Record<Sort, { label: string; compare: (a: WatchlistItem, b: WatchlistItem) => number }> = {
  added: { label: 'Recently added', compare: (a, b) => b.addedAt.localeCompare(a.addedAt) },
  rating: { label: 'Public rating (TMDB)', compare: (a, b) => (b.movie.voteAverage ?? 0) - (a.movie.voteAverage ?? 0) },
  newest: { label: 'Release year', compare: (a, b) => (b.movie.releaseDate ?? '').localeCompare(a.movie.releaseDate ?? '') },
  title: { label: 'Title A–Z', compare: (a, b) => a.movie.title.localeCompare(b.movie.title) },
}

/** A choice that is remembered in this browser. */
function useStored<T extends string>(key: string, fallback: T, allowed: readonly string[]) {
  const [value, setValue] = useState<T>(() => {
    const saved = localStorage.getItem(key)
    return saved && allowed.includes(saved) ? (saved as T) : fallback
  })
  useEffect(() => localStorage.setItem(key, value), [key, value])
  return [value, setValue] as const
}

const chip = (active: boolean) =>
  `px-3 py-1 rounded-full text-xs font-body font-medium transition-colors border ${
    active
      ? 'bg-accent text-white border-accent'
      : 'bg-transparent text-cinema-muted border-cinema-navy-border hover:border-accent/50 hover:text-cinema-text'
  }`

function WatchlistSkeleton() {
  return (
    <div className="grid grid-cols-2 sm:grid-cols-4 lg:grid-cols-6 gap-4">
      {Array.from({ length: 12 }).map((_, i) => (
        <div key={i} className="aspect-poster rounded-xl skeleton" />
      ))}
    </div>
  )
}

export function WatchlistPage() {
  const { region } = useRegion()
  const { user, signInWithGoogle } = useAuth()
  const { data, isLoading } = useWatchlist()
  const [statusFilter, setStatusFilter] = useState<StatusFilter>('all')
  const [platformFilter, setPlatformFilter] = useState<string | null>(null)
  const [showImport, setShowImport] = useState(false)

  const availablePlatforms = useMemo(() => {
    if (!data) return []
    const seen = new Map<string, string>()
    data.forEach((item) => item.movie.platforms.forEach((p) => seen.set(p.platformName, p.displayName)))
    return [...seen.entries()].map(([name, display]) => ({ name, display }))
  }, [data])

  const { data: preferences } = useUserPreferences()
  const [view, setView] = useStored<View>('wm_watchlist_view', 'posters', VIEWS.map((v) => v.id))
  const [sort, setSort] = useStored<Sort>('wm_watchlist_sort', 'added', Object.keys(SORTS))
  const [typeFilter, setTypeFilter] = useState<TypeFilter>('all')
  const [mineOnly, setMineOnly] = useState(false)
  const [query, setQuery] = useState('')
  const [pickId, setPickId] = useState<number | null>(null)
  const myPlatforms = preferences?.platforms ?? []

  const filtered = useMemo(() => {
    if (!data) return []
    const needle = query.trim().toLowerCase()
    return data
      .filter((item) => {
        const names = item.movie.platforms.map((p) => p.platformName)
        if (statusFilter === 'watched' && !item.watchedAt) return false
        if (statusFilter === 'unwatched' && item.watchedAt) return false
        if (typeFilter !== 'all' && item.movie.mediaType !== typeFilter) return false
        if (platformFilter && !names.includes(platformFilter)) return false
        if (mineOnly && !names.some((n) => preferences?.platforms.includes(n))) return false
        return !needle || item.movie.title.toLowerCase().includes(needle)
      })
      .sort(SORTS[sort].compare)
  }, [data, statusFilter, typeFilter, platformFilter, mineOnly, query, sort, preferences])

  const groups = useMemo(() => {
    const byPlatform = new Map<string, { label: string; items: WatchlistItem[] }>()
    const none: WatchlistItem[] = []
    filtered.forEach((item) => {
      if (item.movie.platforms.length === 0) none.push(item)
      item.movie.platforms.forEach((p) => {
        const group = byPlatform.get(p.platformName) ?? { label: p.displayName, items: [] }
        group.items.push(item)
        byPlatform.set(p.platformName, group)
      })
    })
    const rows = [...byPlatform.values()].sort((a, b) => b.items.length - a.items.length)
    if (none.length > 0) rows.push({ label: `Not streaming in ${region.label}`, items: none })
    return rows
  }, [filtered, region])

  const pick = filtered.find((item) => item.id === pickId)

  function pickForMe() {
    const pool = filtered.filter((item) => !item.watchedAt && item.id !== pickId)
    if (pool.length > 0) setPickId(pool[Math.floor(Math.random() * pool.length)].id)
  }

  if (!user) {
    return (
      <div className="max-w-2xl mx-auto px-4 py-16">
        <EmptyState
          icon={<LogIn size={28} />}
          title="Sign in to see your watchlist"
          description={`Keep track of movies and shows you want to watch across streaming services in ${region.label}.`}
          action={
            <button
              onClick={signInWithGoogle}
              className="flex items-center gap-2 px-6 py-3 rounded-lg accent-gradient text-white font-body font-semibold"
            >
              Sign in with Google
            </button>
          }
        />
      </div>
    )
  }

  return (
    <div className="max-w-6xl mx-auto px-4 sm:px-6 py-8">
      {/* Header */}
      <div className="flex items-center justify-between mb-6">
        <div className="flex items-center gap-3">
          <div className="w-1 h-8 rounded-full bg-accent" />
          <div>
            <h1 className="font-heading font-bold text-2xl text-cinema-text flex items-center gap-2">
              <Bookmark size={22} className="text-accent" /> My Watchlist
            </h1>
            <p className="text-cinema-muted text-sm font-body mt-0.5">
              {data ? `${filtered.length} of ${data.length} titles` : '…'}
            </p>
          </div>
        </div>
        <button
          onClick={() => setShowImport((v) => !v)}
          className="flex items-center gap-2 px-4 py-2 rounded-lg border border-cinema-navy-border text-cinema-text text-sm font-body font-medium hover:border-accent/50 transition-colors"
        >
          <Upload size={15} /> {showImport ? 'Close import' : 'Import titles'}
        </button>
      </div>

      {showImport && <ImportPanel />}

      {data && data.length > 0 && (
        <div className="space-y-3 mb-6">
          <div className="flex flex-wrap items-center gap-2">
            <label className="relative flex-1 min-w-48">
              <Search size={14} className="absolute left-3 top-1/2 -translate-y-1/2 text-cinema-muted" />
              <input
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Search your list"
                aria-label="Search your list"
                className="w-full pl-9 pr-3 py-2 rounded-lg bg-cinema-navy border border-cinema-navy-border text-cinema-text text-sm font-body outline-none focus:border-accent/50"
              />
            </label>
            <select
              value={sort}
              onChange={(e) => setSort(e.target.value as Sort)}
              aria-label="Sort by"
              className="px-3 py-2 rounded-lg bg-cinema-navy border border-cinema-navy-border text-cinema-text text-sm font-body"
            >
              {Object.entries(SORTS).map(([id, s]) => (
                <option key={id} value={id}>
                  {s.label}
                </option>
              ))}
            </select>
            <div className="flex rounded-lg border border-cinema-navy-border p-0.5">
              {VIEWS.map(({ id, label, icon: Icon }) => (
                <button
                  key={id}
                  onClick={() => setView(id)}
                  aria-pressed={view === id}
                  className="relative flex items-center gap-1.5 px-3 py-1.5 text-xs font-body text-cinema-text"
                >
                  {view === id && (
                    <motion.span layoutId="view-pill" className="absolute inset-0 rounded-md bg-accent" />
                  )}
                  <Icon size={14} className="relative" />
                  <span className="relative hidden sm:inline">{label}</span>
                </button>
              ))}
            </div>
            <motion.button
              whileTap={{ scale: 0.95 }}
              onClick={pickForMe}
              className="flex items-center gap-2 px-4 py-2 rounded-lg accent-gradient text-white text-sm font-body font-medium"
            >
              <Dice6 size={15} /> Pick for me
            </motion.button>
          </div>

          <div className="flex flex-wrap gap-2">
            {(['all', 'unwatched', 'watched'] as StatusFilter[]).map((s) => (
              <button key={s} onClick={() => setStatusFilter(s)} className={chip(statusFilter === s)}>
                {s.charAt(0).toUpperCase() + s.slice(1)}
              </button>
            ))}
            {(['movie', 'tv'] as const).map((t) => (
              <button key={t} onClick={() => setTypeFilter(typeFilter === t ? 'all' : t)} className={chip(typeFilter === t)}>
                {t === 'tv' ? 'Series' : 'Movies'}
              </button>
            ))}
            {myPlatforms.length > 0 ? (
              <button onClick={() => setMineOnly((v) => !v)} className={chip(mineOnly)}>
                My subscriptions
              </button>
            ) : (
              <Link to="/profile" className={chip(false)}>
                Set my subscriptions
              </Link>
            )}
            {availablePlatforms.map((p) => (
              <button
                key={p.name}
                onClick={() => setPlatformFilter(platformFilter === p.name ? null : p.name)}
                className={chip(platformFilter === p.name)}
              >
                {p.display}
              </button>
            ))}
          </div>
        </div>
      )}

      <AnimatePresence>
        {pick && (
          <motion.div
            key={pick.id}
            initial={{ opacity: 0, y: -16, scale: 0.96 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0 }}
            className="mb-6"
          >
            <div className="flex items-center justify-between mb-2">
              <p className="text-accent font-heading font-semibold">Tonight's pick</p>
              <button onClick={() => setPickId(null)} aria-label="Close pick" className="text-cinema-muted">
                <X size={16} />
              </button>
            </div>
            <ListRow item={pick} highlight />
          </motion.div>
        )}
      </AnimatePresence>

      {isLoading ? (
        <WatchlistSkeleton />
      ) : !data || data.length === 0 ? (
        <EmptyState
          icon={<Bookmark size={28} />}
          title="Your watchlist is empty"
          description="Add movies and shows to track them across platforms and get expiry alerts."
          action={
            <Link
              to="/"
              className="px-6 py-2.5 rounded-lg accent-gradient text-white font-body font-medium text-sm"
            >
              Browse Trending
            </Link>
          }
        />
      ) : filtered.length === 0 ? (
        <p className="text-cinema-muted font-body text-sm text-center py-12">
          No items match the selected filters.
        </p>
      ) : (
        <motion.div key={view} initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }}>
          {view === 'posters' && (
            <div className="grid grid-cols-2 sm:grid-cols-4 lg:grid-cols-6 gap-4">
              <AnimatePresence>
                {filtered.map((item) => (
                  <PosterCard key={item.id} item={item} />
                ))}
              </AnimatePresence>
            </div>
          )}
          {view === 'list' && (
            <div className="space-y-2">
              <AnimatePresence>
                {filtered.map((item) => (
                  <ListRow key={item.id} item={item} />
                ))}
              </AnimatePresence>
            </div>
          )}
          {view === 'platforms' && (
            <div className="space-y-8">
              {groups.map((group) => (
                <section key={group.label}>
                  <h2 className="font-heading font-semibold text-cinema-text mb-3">
                    {group.label}
                    <span className="ml-2 text-xs text-cinema-muted">{group.items.length}</span>
                  </h2>
                  <div className="flex gap-4 overflow-x-auto pt-2 pb-2 scrollbar-hide">
                    {group.items.map((item) => (
                      <div key={item.id} className="w-32 sm:w-40 flex-shrink-0">
                        <PosterCard item={item} />
                      </div>
                    ))}
                  </div>
                </section>
              ))}
            </div>
          )}
        </motion.div>
      )}
    </div>
  )
}
