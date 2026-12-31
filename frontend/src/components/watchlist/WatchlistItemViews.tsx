import { useState } from 'react'
import { motion } from 'framer-motion'
import { Link } from 'react-router-dom'
import { Check, Film, Trash2 } from 'lucide-react'
import type { WatchlistItem } from '@/types'
import { PlatformBadge } from '@/components/common/PlatformBadge'
import { RatingBadge } from '@/components/common/RatingBadge'
import { useRemoveFromWatchlist, useToggleWatched } from '@/hooks/useWatchlist'

const detailPath = (item: WatchlistItem) =>
  `/movie/${item.movie.tmdbId}?type=${item.movie.mediaType}`

const subtitle = (item: WatchlistItem) =>
  [item.movie.releaseDate?.slice(0, 4), item.movie.mediaType === 'tv' ? 'Series' : 'Movie']
    .filter(Boolean)
    .join(' · ')

function Poster({ item }: { item: WatchlistItem }) {
  const [failed, setFailed] = useState(false)
  if (!item.movie.posterUrl || failed) {
    return (
      <div className="w-full h-full flex items-center justify-center bg-cinema-navy-border/40">
        <Film size={20} className="text-cinema-muted/50" />
      </div>
    )
  }
  return (
    <img
      src={item.movie.posterUrl}
      alt={item.movie.title}
      loading="lazy"
      onError={() => setFailed(true)}
      className="w-full h-full object-cover transition-transform duration-500 group-hover:scale-105"
    />
  )
}

function Actions({ item, className }: { item: WatchlistItem; className: string }) {
  const { mutate: remove, isPending: removing } = useRemoveFromWatchlist()
  const { mutate: toggle, isPending: toggling } = useToggleWatched()
  const watched = !!item.watchedAt

  return (
    <div className={`flex gap-1 ${className}`}>
      <motion.button
        whileTap={{ scale: 0.8 }}
        onClick={() => toggle(item.id)}
        disabled={toggling}
        aria-label={`${watched ? 'Mark as unwatched' : 'Mark as watched'}: ${item.movie.title}`}
        className={`p-1.5 rounded-full backdrop-blur-sm transition-colors ${
          watched ? 'bg-green-500 text-white' : 'bg-black/60 text-white hover:bg-green-500'
        }`}
      >
        <Check size={14} />
      </motion.button>
      <motion.button
        whileTap={{ scale: 0.8 }}
        onClick={() => remove(item.id)}
        disabled={removing}
        aria-label={`Remove from watchlist: ${item.movie.title}`}
        className="p-1.5 rounded-full bg-black/60 text-white backdrop-blur-sm transition-colors hover:bg-red-500"
      >
        <Trash2 size={14} />
      </motion.button>
    </div>
  )
}

export function PosterCard({ item, highlight }: { item: WatchlistItem; highlight?: boolean }) {
  const watched = !!item.watchedAt
  return (
    <motion.div
      layout="position"
      initial={{ opacity: 0, scale: 0.92 }}
      animate={{ opacity: 1, scale: 1 }}
      exit={{ opacity: 0, scale: 0.85 }}
      whileHover={{ y: -6 }}
      transition={{ duration: 0.25 }}
      className="group"
    >
      <div
        className={`relative aspect-poster rounded-xl overflow-hidden bg-cinema-card shadow-lg ${
          highlight ? 'ring-2 ring-accent' : 'ring-1 ring-cinema-navy-border'
        }`}
      >
        <Link to={detailPath(item)} className={`block w-full h-full ${watched ? 'opacity-50' : ''}`}>
          <Poster item={item} />
        </Link>
        <div className="absolute top-2 left-2 rounded bg-black/70">
          <RatingBadge value={item.movie.voteAverage} />
        </div>
        {item.expiringPlatforms.length > 0 && (
          <span className="absolute bottom-2 left-2 px-2 py-0.5 rounded bg-accent text-white text-2xs font-body">
            Leaving soon
          </span>
        )}
        <Actions
          item={item}
          className="absolute top-2 right-2 sm:opacity-0 sm:group-hover:opacity-100 sm:group-focus-within:opacity-100 transition-opacity"
        />
      </div>
      <h3 className="mt-2 text-sm font-heading font-semibold text-cinema-text leading-snug line-clamp-1">
        {item.movie.title}
      </h3>
      <p className="text-2xs font-body text-cinema-muted">{subtitle(item)}</p>
      <div className="mt-1 flex items-center gap-1 h-6">
        {item.movie.platforms.slice(0, 4).map((p) => (
          <a
            key={p.platformName}
            href={p.deepLink || undefined}
            target="_blank"
            rel="noopener noreferrer"
            title={`Watch on ${p.displayName}`}
            className="hover:scale-110 transition-transform"
          >
            {p.logoUrl ? (
              <img src={p.logoUrl} alt={p.displayName} loading="lazy" className="w-6 h-6 rounded-md" />
            ) : (
              <span className="text-2xs font-body text-cinema-muted">{p.displayName}</span>
            )}
          </a>
        ))}
      </div>
    </motion.div>
  )
}

export function ListRow({ item, highlight }: { item: WatchlistItem; highlight?: boolean }) {
  return (
    <motion.div
      layout="position"
      initial={{ opacity: 0, x: -12 }}
      animate={{ opacity: 1, x: 0 }}
      exit={{ opacity: 0, x: 12 }}
      transition={{ duration: 0.2 }}
      className={`group flex items-center gap-3 p-2 rounded-lg bg-cinema-navy border ${
        highlight ? 'border-accent' : 'border-cinema-navy-border'
      }`}
    >
      <Link to={detailPath(item)} className="w-10 h-14 flex-shrink-0 rounded overflow-hidden">
        <Poster item={item} />
      </Link>
      <Link to={detailPath(item)} className={`flex-1 min-w-0 ${item.watchedAt ? 'opacity-50' : ''}`}>
        <h3 className="text-sm font-heading font-semibold text-cinema-text line-clamp-1">
          {item.movie.title}
        </h3>
        <p className="text-2xs font-body text-cinema-muted">
          {subtitle(item)}
          {item.expiringPlatforms.length > 0 && ' · Leaving soon'}
        </p>
      </Link>
      <div className="hidden sm:flex gap-1.5">
        {item.movie.platforms.slice(0, 3).map((p) => (
          <PlatformBadge key={p.platformName} platform={p} size="sm" />
        ))}
      </div>
      <RatingBadge value={item.movie.voteAverage} />
      <Actions item={item} className="flex-shrink-0" />
    </motion.div>
  )
}
