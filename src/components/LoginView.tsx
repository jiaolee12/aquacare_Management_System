import React, { useEffect, useState } from 'react';
import { KeyRound, Lock, ShieldCheck } from 'lucide-react';
import { Language, Translations } from '../i18n/translations';
import { User } from '../engine/shopEngine';
import { apiFetch } from '../engine/apiClient';
import { AquaLogo } from './AquaLogo';
import {
  LanguageSelector,
  LiveDateTimeBadge,
  ThemeMode,
  ThemeToggle,
} from './Controls';

interface LoginViewProps {
  t: Translations;
  lang: Language;
  onLangChange: (lang: Language) => void;
  timeZone: string;
  theme: ThemeMode;
  onThemeToggle: () => void;
  onLogin: (user: User, token: string) => void;
}

export const LoginView: React.FC<LoginViewProps> = ({
  t,
  lang,
  onLangChange,
  timeZone,
  theme,
  onThemeToggle,
  onLogin,
}) => {
  const [checkingStatus, setCheckingStatus] = useState(true);
  const [needsSetup, setNeedsSetup] = useState(false);
  const [envAdminActive, setEnvAdminActive] = useState(false);

  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [lockedUntil, setLockedUntil] = useState<number | null>(null);
  const [now, setNow] = useState(Date.now());

  const isLocked = lockedUntil !== null && now < lockedUntil;

  useEffect(() => {
    let cancelled = false;
    const loadStatus = async () => {
      try {
        const res = await apiFetch('api/auth/status');
        if (!res.ok) throw new Error('status');
        const data = (await res.json()) as { needsSetup?: boolean; envAdminActive?: boolean };
        if (!cancelled) {
          const setup = Boolean(data.needsSetup);
          setNeedsSetup(setup);
          setEnvAdminActive(Boolean(data.envAdminActive));
          if (setup) {
            setUsername('admin');
          }
        }
      } catch {
        if (!cancelled) {
          setError(t.errServerError);
        }
      } finally {
        if (!cancelled) {
          setCheckingStatus(false);
        }
      }
    };
    void loadStatus();
    return () => {
      cancelled = true;
    };
  }, [t.errServerError]);

  useEffect(() => {
    if (lockedUntil === null) return;
    const id = window.setInterval(() => {
      const current = Date.now();
      setNow(current);
      if (current >= lockedUntil) {
        setLockedUntil(null);
        setError('');
      }
    }, 250);
    return () => window.clearInterval(id);
  }, [lockedUntil]);

  const handleLoginSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (isLocked || submitting) return;

    setSubmitting(true);
    setError('');
    try {
      const res = await apiFetch('api/auth/login', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          username: username.trim(),
          password,
        }),
      });
      const data = (await res.json()) as {
        user?: User;
        token?: string;
        error?: string;
        retryAfterMs?: number;
      };

      if (res.ok && data.user && data.token) {
        setPassword('');
        onLogin(data.user, data.token);
        return;
      }

      setPassword('');
      if (res.status === 429) {
        const waitMs = typeof data.retryAfterMs === 'number' ? data.retryAfterMs : 5000;
        setLockedUntil(Date.now() + waitMs);
        setNow(Date.now());
        setError(t.errLockout);
      } else if (data.error === 'ACCOUNT_DISABLED') {
        setError(t.errAccountDisabled);
      } else {
        setError(t.errWrongCreds);
      }
    } catch {
      setError(t.errServerError);
    } finally {
      setSubmitting(false);
    }
  };

  const handleSetupSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (submitting) return;

    const cleanUser = username.trim();
    const cleanDisplay = displayName.trim();

    if (!/^[a-zA-Z0-9_.-]{3,32}$/.test(cleanUser)) {
      setError(t.setupErrUsernameFormat);
      return;
    }
    if (!cleanDisplay) {
      setError(t.usersDisplayNameLabel);
      return;
    }
    if (password.length < 6) {
      setError(t.setupErrPasswordMin);
      return;
    }
    if (password !== confirmPassword) {
      setError(t.setupErrPasswordMismatch);
      return;
    }

    setSubmitting(true);
    setError('');
    try {
      const res = await apiFetch('api/auth/setup', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          username: cleanUser,
          displayName: cleanDisplay,
          password,
        }),
      });
      const data = (await res.json()) as {
        user?: User;
        token?: string;
        error?: string;
      };

      if (res.ok && data.user && data.token) {
        setPassword('');
        setConfirmPassword('');
        onLogin(data.user, data.token);
        return;
      }

      if (res.status === 409) {
        setNeedsSetup(false);
        setPassword('');
        setConfirmPassword('');
        setError('');
        return;
      }

      if (data.error === 'INVALID_USERNAME') setError(t.setupErrUsernameFormat);
      else if (data.error === 'INVALID_PASSWORD_LENGTH') setError(t.setupErrPasswordMin);
      else setError(t.errServerError);
    } catch {
      setError(t.errServerError);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#F4F7FB] text-slate-800 dark:bg-[#0B1120] dark:text-slate-100 flex flex-col transition-colors">
      <header className="w-full px-6 py-4 flex flex-wrap items-center justify-between gap-4 border-b border-slate-200/80 bg-white/80 backdrop-blur-xs dark:border-slate-800 dark:bg-slate-900/80">
        <div className="flex items-center gap-3">
          <AquaLogo size={32} />
          <span className="font-display text-base font-bold tracking-tight text-sky-700 dark:text-sky-400 whitespace-nowrap">
            {t.business}
          </span>
        </div>
        <div className="flex flex-wrap items-center gap-2.5">
          <LiveDateTimeBadge timeZone={timeZone} className="hidden sm:inline-flex" />
          <LanguageSelector lang={lang} onChange={onLangChange} t={t} />
          <ThemeToggle theme={theme} onToggle={onThemeToggle} t={t} />
        </div>
      </header>

      <main className="flex-1 flex items-center justify-center p-6">
        <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-8 shadow-sm dark:border-slate-800 dark:bg-slate-900">
          <div className="flex flex-col items-center text-center mb-7">
            <AquaLogo size={96} className="mb-4" />
            <h1 className="font-display text-2xl font-bold tracking-tight text-sky-800 dark:text-sky-300">
              {t.business}
            </h1>
            <p className="text-sm font-medium text-slate-700 dark:text-slate-200 mt-2">
              {needsSetup ? t.setupTitle : t.signInTitle}
            </p>
            {needsSetup && (
              <p className="text-xs text-slate-500 dark:text-slate-400 mt-1 leading-relaxed max-w-xs">
                {t.setupSubtitle}
              </p>
            )}
          </div>

          {checkingStatus ? (
            <div className="py-8 text-center text-xs text-slate-500 dark:text-slate-400">
              ...
            </div>
          ) : needsSetup ? (
            <form onSubmit={handleSetupSubmit} className="space-y-4">
              <div>
                <label
                  htmlFor="setup-display-name"
                  className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1.5"
                >
                  {t.usersDisplayNameLabel}
                </label>
                <input
                  id="setup-display-name"
                  type="text"
                  value={displayName}
                  onChange={(e) => setDisplayName(e.target.value)}
                  placeholder={t.setupDisplayNamePlaceholder}
                  required
                  className="w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder-slate-400 focus:border-sky-600 focus:outline-none focus:ring-2 focus:ring-sky-600/20 dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100 dark:focus:border-sky-400"
                />
              </div>

              <div>
                <label
                  htmlFor="setup-username"
                  className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1.5"
                >
                  {t.username}
                </label>
                <input
                  id="setup-username"
                  type="text"
                  autoComplete="username"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  required
                  className="w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder-slate-400 focus:border-sky-600 focus:outline-none focus:ring-2 focus:ring-sky-600/20 dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100 dark:focus:border-sky-400"
                />
              </div>

              <div>
                <label
                  htmlFor="setup-password"
                  className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1.5"
                >
                  {t.password}
                </label>
                <input
                  id="setup-password"
                  type="password"
                  autoComplete="new-password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder={t.usersPasswordMinHint}
                  required
                  className="w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder-slate-400 focus:border-sky-600 focus:outline-none focus:ring-2 focus:ring-sky-600/20 dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100 dark:focus:border-sky-400"
                />
              </div>

              <div>
                <label
                  htmlFor="setup-confirm"
                  className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1.5"
                >
                  {t.setupConfirmPassword}
                </label>
                <input
                  id="setup-confirm"
                  type="password"
                  autoComplete="new-password"
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  required
                  className="w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder-slate-400 focus:border-sky-600 focus:outline-none focus:ring-2 focus:ring-sky-600/20 dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100 dark:focus:border-sky-400"
                />
              </div>

              {error && (
                <p
                  role="alert"
                  className="text-xs font-semibold text-rose-600 dark:text-rose-400 flex items-center gap-1.5"
                >
                  <Lock className="h-3.5 w-3.5 shrink-0" />
                  <span>{error}</span>
                </p>
              )}

              <button
                type="submit"
                disabled={submitting}
                className="w-full inline-flex items-center justify-center gap-2 rounded-xl bg-sky-600 px-4 py-2.5 text-sm font-bold text-white transition-colors hover:bg-sky-700 disabled:bg-slate-300 disabled:text-slate-500 dark:bg-sky-500 dark:text-slate-950 dark:hover:bg-sky-400 cursor-pointer"
              >
                <ShieldCheck className="h-4 w-4" />
                <span>{t.setupCreateAdminBtn}</span>
              </button>
            </form>
          ) : (
            <form onSubmit={handleLoginSubmit} className="space-y-4">
              <div>
                <label
                  htmlFor="login-username"
                  className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1.5"
                >
                  {t.username}
                </label>
                <input
                  id="login-username"
                  type="text"
                  autoComplete="username"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  disabled={isLocked || submitting}
                  className="w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder-slate-400 focus:border-sky-600 focus:outline-none focus:ring-2 focus:ring-sky-600/20 disabled:opacity-60 dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100 dark:focus:border-sky-400"
                />
              </div>

              <div>
                <label
                  htmlFor="login-password"
                  className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1.5"
                >
                  {t.password}
                </label>
                <input
                  id="login-password"
                  type="password"
                  autoComplete="current-password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  disabled={isLocked || submitting}
                  className="w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder-slate-400 focus:border-sky-600 focus:outline-none focus:ring-2 focus:ring-sky-600/20 disabled:opacity-60 dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100 dark:focus:border-sky-400"
                />
              </div>

              {error && (
                <p
                  role="alert"
                  className="text-xs font-semibold text-rose-600 dark:text-rose-400 flex items-center gap-1.5"
                >
                  <Lock className="h-3.5 w-3.5 shrink-0" />
                  <span>{error}</span>
                </p>
              )}

              <button
                type="submit"
                disabled={isLocked || submitting}
                className="w-full inline-flex items-center justify-center gap-2 rounded-xl bg-sky-600 px-4 py-2.5 text-sm font-bold text-white transition-colors hover:bg-sky-700 disabled:bg-slate-300 disabled:text-slate-500 dark:bg-sky-500 dark:text-slate-950 dark:hover:bg-sky-400 dark:disabled:bg-slate-800 dark:disabled:text-slate-500 cursor-pointer"
              >
                <KeyRound className="h-4 w-4" />
                <span>{t.signInBtn}</span>
              </button>

              {envAdminActive && (
                <p className="text-xs text-center text-slate-500 dark:text-slate-400 pt-1">
                  {t.envAdminNotice}
                </p>
              )}
            </form>
          )}
        </div>
      </main>
    </div>
  );
};
