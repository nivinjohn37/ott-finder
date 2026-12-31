import type { Region } from '@/lib/region'

// Ticketing providers offer no public API, so booking is a hand-off to a search page.
// India: BookMyShow. Australia: a session-times search, which lists nearby cinemas.
export function ticketLink(title: string, region: Region): { url: string; label: string } {
  if (region.code === 'IN') {
    return {
      url: `https://in.bookmyshow.com/explore/home/search?q=${encodeURIComponent(title)}`,
      label: 'Book Tickets',
    }
  }
  const query = encodeURIComponent(`${title} movie session times near me`)
  return { url: `https://www.google.com/search?q=${query}&gl=au`, label: 'Find Sessions' }
}
