export interface ApiResponse<T> {
  success: boolean
  data: T | null
  error: { code: string; message: string } | null
  timestamp: string
}

export interface OttAvailability {
  platformName: string
  displayName: string
  logoUrl: string | null
  deepLink: string | null
  availableUntil: string | null
}

export interface MovieSearchResult {
  tmdbId: number
  title: string
  posterUrl: string | null
  backdropUrl: string | null
  overview: string | null
  releaseDate: string | null
  mediaType: 'movie' | 'tv'
  voteAverage: number
  platforms: OttAvailability[]
}

export interface CastMember {
  personId?: number | null
  name: string
  character: string
  profileUrl: string | null
}

export interface CrewMember {
  personId?: number | null
  name: string
  job: string
  profileUrl: string | null
}

export interface PersonFilmography {
  personId: number
  name: string | null
  profileUrl: string | null
  knownFor: string | null
  credits: MovieSearchResult[]
}

export interface MovieDetail extends MovieSearchResult {
  voteCount: number
  trailerKey: string | null
  tagline: string | null
  runtime: number | null
  genres: string[]
  cast: CastMember[]
  crew: CrewMember[]
}

export interface MovieSummary {
  tmdbId: number
  title: string
  posterUrl: string | null
  mediaType: 'movie' | 'tv'
  voteAverage: number
  releaseDate?: string | null
}

export interface WatchlistItem {
  id: number
  movie: MovieSummary & { platforms: OttAvailability[] }
  addedAt: string
  watchedAt: string | null
  expiringPlatforms: OttAvailability[]
}

export interface UserMe {
  uid: string
  email: string
  displayName: string | null
  role: 'user' | 'admin'
}

export interface UserStats {
  favouriteGenre: string | null
  totalWatchlist: number
  totalWatched: number
}

export interface UserPreferences {
  genres: string[]
  platforms: string[]
}

export interface AdminStats {
  totalUsers: number
  totalWatchlistEntries: number
  totalMoviesInDb: number
  totalPlatforms: number
  totalReviews: number
  activeGroups: number
}

export interface AdminReviewDto {
  id: number
  movieTmdbId: number
  movieTitle: string
  userDisplayName: string
  userEmail: string
  rating: number
  note: string | null
  createdAt: string
  likeCount: number
  reportCount: number
}

export interface AdminReviewsPage {
  reviews: AdminReviewDto[]
  totalElements: number
  totalPages: number
  page: number
}

export interface AdminContentStats {
  topReviewedMovies: { tmdbId: number; title: string; reviewCount: number; avgRating: number }[]
  ratingDistribution: { rating: number; count: number }[]
  topPlatforms: { displayName: string; count: number }[]
}

export interface AdminUserDto {
  id: number
  email: string
  displayName: string | null
  role: string
  joinedAt: string | null
  watchlistCount: number
  reviewCount: number
  blacklisted: boolean
}

export interface ReviewDto {
  id: number
  userDisplayName: string
  userAvatarUrl: string | null
  rating: number
  note: string | null
  createdAt: string
  updatedAt: string | null
  isOwn: boolean
  likeCount: number
  isLikedByMe: boolean
  reportCount: number
}

export interface ReviewsResponse {
  totalReviews: number
  averageRating: number
  myReview: ReviewDto | null
  reviews: ReviewDto[]
  hasMore: boolean
}

export interface GroupMemberDto {
  userId: number
  displayName: string
  role: 'admin' | 'member'
  joinedAt: string | null
}

export interface GroupDto {
  id: number
  name: string
  inviteCode: string
  memberCount: number
  createdAt: string
  isAdmin: boolean
  members: GroupMemberDto[]
}

export interface MemberProgressDto {
  displayName: string
  watched: boolean
  watchedAt: string | null
}

export interface GroupWatchlistItemDto {
  id: number
  movie: MovieSearchResult
  addedByName: string
  addedAt: string
  currentUserWatched: boolean
  watchedCount: number
  totalMembers: number
  progress: MemberProgressDto[]
}

export interface LeaderboardEntryDto {
  userId: number
  displayName: string
  watchedCount: number
  totalItems: number
  percentage: number
  rank: number
}

export interface GroupSuggestionDto {
  id: number
  movie: MovieSearchResult
  suggestedByName: string
  upvotes: number
  downvotes: number
  currentUserVote: number
  suggestedAt: string
}

export interface BadgeDto {
  badgeType: string
  earnedAt: string
}

export interface AiFeatureStat {
  feature: string
  totalCalls: number
  claudeCalls: number
  cacheHits: number
  inputTokens: number
  outputTokens: number
  estimatedCostUsd: number
}

export interface AiDayBucket {
  date: string
  totalCalls: number
  claudeCalls: number
}

export interface AiUsageStats {
  totalCallsToday: number
  totalCallsThisWeek: number
  claudeCallsThisWeek: number
  cacheHitsThisWeek: number
  cacheHitRatePct: number
  totalInputTokensThisWeek: number
  totalOutputTokensThisWeek: number
  estimatedCostUsdThisWeek: number
  byFeature: AiFeatureStat[]
  dailyTrend: AiDayBucket[]
}

export interface MoodAnswers {
  mood: string
  audience: string
  language: string
  mediaType: string
  era: string
  length: string
}

export interface MovieSuggestion {
  movie: MovieSearchResult
  reason: string
  movieLanguage: string | null
  tmdbFound: boolean
}

export interface ReviewSummary {
  summary: string
  keywords: string[]
  spoilers: boolean
}

export interface ShelvesResult {
  topRatedNetflix: MovieSearchResult[]
  hiddenGems: MovieSearchResult[]
  newArrivals: MovieSearchResult[]
  leavingSoon: MovieSearchResult[]
  forYou: MovieSearchResult[]
}

export type MediaType = 'movie' | 'tv'

export const PLATFORM_COLORS: Record<string, string> = {
  disneyplus: '#4C7BE8',
  stan: '#0A9BF5',
  binge: '#B44CF0',
  paramountplus: '#2F7BFF',
  appletv: '#A0A0A8',
  hbomax: '#8B5CF6',
  abciview: '#E0457B',
  sbsondemand: '#F2A33A',
  netflix: '#E50914',
  primevideo: '#00A8E0',
  prime: '#00A8E0',
  jiohotstar: '#1F80E0',
  hotstar: '#1F80E0',
  jiocinema: '#8B4CF7',
  sonyliv: '#C40A0A',
  zee5: '#7B2FBE',
  mxplayer: '#00D4FF',
}

export function getPlatformColor(name: string): string {
  const key = name.toLowerCase().replace(/\s+/g, '')
  return PLATFORM_COLORS[key] ?? '#8899AA'
}

export interface ImportCandidate {
  tmdbId: number
  mediaType: 'movie' | 'tv'
  title: string
  releaseDate?: string | null
  posterUrl?: string | null
  inWatchlist: boolean
}

export interface ImportPreviewItem {
  input: string
  title: string
  rating?: number | null
  status: 'MATCHED' | 'AMBIGUOUS' | 'NOT_FOUND' | 'LOOKUP_FAILED' | 'SKIPPED'
  candidates: ImportCandidate[]
}

export interface ImportPreviewPage {
  items: ImportPreviewItem[]
  nextOffset?: number | null
  total: number
}

export interface ImportAddResult {
  tmdbId: number
  mediaType: 'movie' | 'tv'
  status: 'ADDED' | 'ALREADY_ADDED' | 'LIMIT_REACHED' | 'CONFLICT' | 'FAILED'
}
