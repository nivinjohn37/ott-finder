import { useState, type ChangeEvent } from 'react'
import { useAddImport, usePreviewImport } from '@/hooks/useWatchlist'
import type { ImportAddResult, ImportCandidate, ImportPreviewItem } from '@/types'

const MAX_CHARS = 20_000
const MAX_FREE_TEXT_CHARS = 5000

const RESULT_LABELS: Record<ImportAddResult['status'], string> = {
  ADDED: 'Added',
  ALREADY_ADDED: 'Already in your watchlist',
  LIMIT_REACHED: 'Not added: watchlist limit reached',
  CONFLICT: 'Not added: clashes with a different title already saved',
  FAILED: 'Not added: something went wrong, try again',
}

const keyOf = (c: { tmdbId: number; mediaType: string }) => `${c.mediaType}:${c.tmdbId}`

const describe = (c: ImportCandidate) =>
  `${c.title} (${c.mediaType === 'tv' ? 'Series' : 'Movie'}${c.releaseDate ? `, ${c.releaseDate.slice(0, 4)}` : ''})`

export function ImportPanel() {
  const [text, setText] = useState('')
  const [freeText, setFreeText] = useState(false)
  const [fileError, setFileError] = useState<string | null>(null)
  // For each preview line, the key of the title to add ('' = do not add)
  const [picks, setPicks] = useState<string[]>([])
  const preview = usePreviewImport()
  const add = useAddImport()

  const [progress, setProgress] = useState<{ done: number; total: number } | null>(null)

  const limit = freeText ? MAX_FREE_TEXT_CHARS : MAX_CHARS
  const tooLong = text.length > limit
  const items = preview.data?.filter((item) => item.status !== 'SKIPPED')
  const skipped = preview.data?.filter((item) => item.status === 'SKIPPED') ?? []
  const count = (status: ImportPreviewItem['status']) =>
    items?.filter((item) => item.status === status).length ?? 0

  function reset() {
    preview.reset()
    add.reset()
    setPicks([])
  }

  async function loadFile(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    e.target.value = ''
    if (!file) return
    const content = await file.text()
    if (content.length > MAX_CHARS) {
      setFileError(`That file is too long. The limit is ${MAX_CHARS.toLocaleString()} characters.`)
      return
    }
    setFileError(null)
    setText(content)
    reset()
  }

  async function findTitles() {
    reset()
    setProgress(null)
    const all = await preview
      .mutateAsync({ text, freeText, onProgress: (done, total) => setProgress({ done, total }) })
      .catch(() => null)
    if (!all) return
    const found = all.filter((item) => item.status !== 'SKIPPED')
    // Only a single exact match is ticked for you; several matches need your choice
    setPicks(
      found.map((item) =>
        item.status === 'MATCHED' && !item.candidates[0].inWatchlist ? keyOf(item.candidates[0]) : ''
      )
    )
  }

  const chosen = (items ?? []).flatMap((item, i) => item.candidates.filter((c) => keyOf(c) === picks[i]))

  const setPick = (index: number, value: string) =>
    setPicks((old) => old.map((p, i) => (i === index ? value : p)))

  // The first candidate is TMDB's top result. Only used when you press the button.
  const pickTopResults = () =>
    setPicks((old) =>
      old.map((pick, i) => {
        const item = items?.[i]
        if (pick || item?.status !== 'AMBIGUOUS') return pick
        const top = item.candidates[0]
        return top.inWatchlist ? '' : keyOf(top)
      })
    )

  return (
    <div className="mb-8 rounded-xl border border-cinema-navy-border bg-cinema-navy p-4 space-y-3">
      <p className="text-cinema-muted text-sm font-body">
        Paste or type titles, one per line, or load a .txt file. A rating after a title is optional
        and is not saved.
      </p>
      <textarea
        value={text}
        onChange={(e) => {
          setText(e.target.value)
          reset()
        }}
        rows={6}
        placeholder={'Black Doves 7.2\nKaala Paani\nVelma'}
        className="w-full rounded-lg border border-cinema-navy-border bg-cinema-surface p-3 text-sm font-body text-cinema-text"
      />
      {tooLong && (
        <p className="text-accent text-sm font-body">
          {text.length.toLocaleString()} characters. The limit is {limit.toLocaleString()}
          {freeText ? ' for the AI option. Untick it for a list.' : '. Import the rest separately.'}
        </p>
      )}
      <div className="flex flex-wrap items-center gap-4">
        <input
          type="file"
          accept=".txt,text/plain"
          onChange={loadFile}
          aria-label="Load a text file"
          className="text-xs font-body text-cinema-muted"
        />
        <label className="flex items-center gap-2 text-xs font-body text-cinema-muted">
          <input
            type="checkbox"
            checked={freeText}
            onChange={(e) => {
              setFreeText(e.target.checked)
              reset()
            }}
          />
          This is a message or paragraph (uses AI to pick out the titles)
        </label>
        <button
          onClick={findTitles}
          disabled={!text.trim() || tooLong || preview.isPending}
          className="ml-auto px-4 py-2 rounded-lg accent-gradient text-white text-sm font-body font-medium disabled:opacity-50"
        >
          {preview.isPending
            ? progress
              ? `Searching… ${progress.done} of ${progress.total}`
              : 'Searching…'
            : 'Find titles'}
        </button>
      </div>

      {fileError && <p className="text-accent text-sm font-body">{fileError}</p>}
      {preview.isError && <p className="text-accent text-sm font-body">{preview.error.message}</p>}
      {items && items.length === 0 && (
        <p className="text-cinema-muted text-sm font-body">No titles found in that text.</p>
      )}

      {items && items.length > 0 && !add.data && (
        <>
          <p className="text-cinema-text text-sm font-body">
            {items.length} titles read: {count('MATCHED')} matched, {count('AMBIGUOUS')} with several
            matches, {count('NOT_FOUND')} not found
            {count('LOOKUP_FAILED') > 0 && `, ${count('LOOKUP_FAILED')} could not be checked`}
          </p>
          {count('AMBIGUOUS') > 0 && (
            <button
              onClick={pickTopResults}
              className="px-3 py-1.5 rounded-lg border border-cinema-navy-border text-cinema-text text-xs font-body hover:border-accent/50"
            >
              Pick the top TMDB result for those with several matches
            </button>
          )}
          {skipped.length > 0 && (
            <details className="text-xs font-body text-cinema-muted">
              <summary className="cursor-pointer">
                {skipped.length} lines skipped as headings or notes
              </summary>
              <ul className="mt-1 space-y-0.5">
                {skipped.map((item) => (
                  <li key={item.input}>{item.input}</li>
                ))}
              </ul>
            </details>
          )}
          <ul className="divide-y divide-cinema-navy-border">
            {items.map((item, i) => (
              <PreviewRow key={item.input} item={item} pick={picks[i] ?? ''} onPick={(v) => setPick(i, v)} />
            ))}
          </ul>
          <button
            onClick={() => add.mutate(chosen.map((c) => ({ tmdbId: c.tmdbId, mediaType: c.mediaType })))}
            disabled={chosen.length === 0 || add.isPending}
            className="px-4 py-2 rounded-lg accent-gradient text-white text-sm font-body font-medium disabled:opacity-50"
          >
            {add.isPending ? 'Adding…' : `Add ${chosen.length} to watchlist`}
          </button>
          {add.isError && <p className="text-accent text-sm font-body">{add.error.message}</p>}
        </>
      )}

      {add.data && (
        <p className="text-cinema-text text-sm font-body">
          {add.data.filter((r) => r.status === 'ADDED').length} of {add.data.length} added.
        </p>
      )}
      {add.data && (
        <ul className="space-y-1 text-sm font-body">
          {add.data.map((result, i) => (
            <li key={keyOf(result)} className="text-cinema-text">
              {chosen[i] ? describe(chosen[i]) : keyOf(result)}:{' '}
              <span className="text-cinema-muted">{RESULT_LABELS[result.status]}</span>
            </li>
          ))}
          {items?.map((item, i) =>
            picks[i] ? null : (
              <li key={item.input} className="text-cinema-muted">
                {item.title}: not added
                {item.status === 'NOT_FOUND' && ' (not found)'}
                {item.status === 'LOOKUP_FAILED' && ' (could not check)'}
              </li>
            )
          )}
        </ul>
      )}
    </div>
  )
}

function PreviewRow({
  item,
  pick,
  onPick,
}: {
  item: ImportPreviewItem
  pick: string
  onPick: (value: string) => void
}) {
  const selected = item.candidates.find((c) => keyOf(c) === pick) ?? item.candidates[0]

  return (
    <li className="flex items-center gap-3 py-2">
      {selected?.posterUrl ? (
        <img src={selected.posterUrl} alt="" className="w-10 h-14 rounded object-cover" />
      ) : (
        <div className="w-10 h-14 rounded bg-cinema-surface" />
      )}
      <div className="flex-1 min-w-0">
        <p className="text-cinema-text text-sm font-body truncate">
          {item.title}
          {item.rating != null && <span className="text-cinema-muted"> · {item.rating}</span>}
        </p>
        {item.status === 'MATCHED' && (
          <p className="text-cinema-muted text-xs font-body">
            {describe(item.candidates[0])}
            {item.candidates[0].inWatchlist && ' · already in your watchlist'}
          </p>
        )}
        {item.status === 'AMBIGUOUS' && (
          <select
            value={pick}
            onChange={(e) => onPick(e.target.value)}
            aria-label={`Which ${item.title}?`}
            className="mt-1 max-w-full rounded border border-cinema-navy-border bg-cinema-surface text-xs font-body text-cinema-text p-1"
          >
            <option value="">Several matches: choose one</option>
            {item.candidates.map((c) => (
              <option key={keyOf(c)} value={keyOf(c)} disabled={c.inWatchlist}>
                {describe(c)}
                {c.inWatchlist ? ' · already added' : ''}
              </option>
            ))}
          </select>
        )}
        {item.status === 'NOT_FOUND' && (
          <p className="text-accent text-xs font-body">Not found. Check the spelling.</p>
        )}
        {item.status === 'LOOKUP_FAILED' && (
          <p className="text-accent text-xs font-body">Couldn't check. Press Find titles to retry.</p>
        )}
      </div>
      {item.status === 'MATCHED' && !item.candidates[0].inWatchlist && (
        <input
          type="checkbox"
          checked={pick !== ''}
          onChange={(e) => onPick(e.target.checked ? keyOf(item.candidates[0]) : '')}
          aria-label={`Add ${item.title}`}
        />
      )}
    </li>
  )
}
