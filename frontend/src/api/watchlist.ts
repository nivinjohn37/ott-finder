import type { ApiResponse, ImportAddResult, ImportPreviewItem, ImportPreviewPage, WatchlistItem } from '@/types'
import api from './axios'

export async function getWatchlist(): Promise<WatchlistItem[]> {
  const res = await api.get<ApiResponse<WatchlistItem[]>>('/watchlist')
  return res.data.data ?? []
}

export async function addToWatchlist(movieId: number, mediaType: string): Promise<WatchlistItem> {
  const res = await api.post<ApiResponse<WatchlistItem>>('/watchlist', { movieId, mediaType })
  if (!res.data.data) throw new Error('Failed to add to watchlist')
  return res.data.data
}

export async function removeFromWatchlist(watchlistId: number): Promise<void> {
  await api.delete(`/watchlist/${watchlistId}`)
}

export async function getExpiringWatchlist(): Promise<WatchlistItem[]> {
  const res = await api.get<ApiResponse<WatchlistItem[]>>('/watchlist/expiring')
  return res.data.data ?? []
}

export async function toggleWatched(watchlistId: number): Promise<WatchlistItem> {
  const res = await api.patch<ApiResponse<WatchlistItem>>(`/watchlist/${watchlistId}/watched`)
  if (!res.data.data) throw new Error('Failed to toggle watched')
  return res.data.data
}

export async function previewImport(
  text: string,
  freeText: boolean,
  onProgress: (done: number, total: number) => void
): Promise<ImportPreviewItem[]> {
  const items: ImportPreviewItem[] = []
  let offset: number | null = 0
  while (offset !== null) {
    const res: { data: ApiResponse<ImportPreviewPage> } = await api.post<ApiResponse<ImportPreviewPage>>(
      '/watchlist/import/preview',
      { text, freeText, offset },
      { timeout: 120_000 }
    )
    const page = res.data.data
    if (!page) break
    items.push(...page.items)
    offset = page.nextOffset ?? null
    onProgress(items.length, page.total)
  }
  return items
}

export async function addImport(
  items: { tmdbId: number; mediaType: string }[]
): Promise<ImportAddResult[]> {
  // Small requests so that a long list does not hit the request timeout
  const results: ImportAddResult[] = []
  for (let i = 0; i < items.length; i += 10) {
    const res = await api.post<ApiResponse<ImportAddResult[]>>(
      '/watchlist/import',
      { items: items.slice(i, i + 10) },
      { timeout: 60_000 }
    )
    results.push(...(res.data.data ?? []))
  }
  return results
}
