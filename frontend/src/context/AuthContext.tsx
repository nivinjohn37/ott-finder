import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import {
  GoogleAuthProvider,
  signInWithPopup,
  signInWithRedirect,
  getRedirectResult,
  signOut,
  onAuthStateChanged,
  type User,
} from 'firebase/auth'
import { auth } from '@/lib/firebase'
import { queryClient } from '@/lib/queryClient'

interface AuthContextValue {
  user: User | null
  loading: boolean
  signInWithGoogle: () => Promise<void>
  logout: () => Promise<void>
  refreshUser: () => void
}

const AuthContext = createContext<AuthContextValue | null>(null)

function describeSignInError(err: unknown): string {
  const code = (err as { code?: string }).code
  if (code === 'auth/popup-blocked') {
    return 'Your browser blocked the Google sign-in window. Allow pop-ups for this site, or turn off any pop-up or ad blocker for it, then try again.'
  }
  if (code === 'auth/user-disabled') {
    return 'Your account has been suspended. Please contact support.'
  }
  return `Sign-in did not work (${code ?? 'unknown error'}). Please try again.`
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null)
  const [loading, setLoading] = useState(true)
  const [signInError, setSignInError] = useState<string | null>(null)

  useEffect(() => {
    // Process any pending redirect result (needed when running as a PWA/standalone app)
    getRedirectResult(auth).catch((err: unknown) => setSignInError(describeSignInError(err)))
    const unsub = onAuthStateChanged(auth, (u) => {
      setUser(u)
      setLoading(false)
    })
    return unsub
  }, [])

  async function signInWithGoogle() {
    setSignInError(null)
    const provider = new GoogleAuthProvider()
    provider.setCustomParameters({ prompt: 'select_account' })
    try {
      await signInWithPopup(auth, provider)
    } catch (err: unknown) {
      const code = (err as { code?: string }).code
      // The full-page redirect only completes when Firebase's sign-in pages are on our own domain
      if (code === 'auth/popup-blocked' && auth.config.authDomain === window.location.host) {
        await signInWithRedirect(auth, provider)
      } else if (code !== 'auth/popup-closed-by-user' && code !== 'auth/cancelled-popup-request') {
        setSignInError(describeSignInError(err))
      }
    }
  }

  async function logout() {
    await signOut(auth)
    queryClient.clear()
  }

  function refreshUser() {
    // Firebase mutates the User object in-place after updateProfile; create a new
    // object reference so React sees the change and re-renders dependent components.
    if (auth.currentUser) {
      setUser(Object.assign(Object.create(Object.getPrototypeOf(auth.currentUser)), auth.currentUser))
    }
  }

  return (
    <AuthContext.Provider value={{ user, loading, signInWithGoogle, logout, refreshUser }}>
      {children}
      {signInError && (
        <div
          role="alert"
          className="fixed bottom-4 left-4 right-4 z-[100] mx-auto flex max-w-lg items-start gap-3 rounded-xl border border-accent bg-cinema-navy p-4 text-sm font-body text-cinema-text shadow-xl"
        >
          <p className="flex-1">{signInError}</p>
          <button onClick={() => setSignInError(null)} className="text-cinema-muted">
            Dismiss
          </button>
        </div>
      )}
    </AuthContext.Provider>
  )
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider')
  return ctx
}
