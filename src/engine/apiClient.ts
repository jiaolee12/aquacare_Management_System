import {
  NotificationRecord,
  ShopSnapshot,
  User,
  UserRole,
  defaultPricingConfig,
} from './shopEngine';

const LOCAL_DB_KEY = 'aquacare_browser_db_v1';
const USERNAME_RE = /^[a-zA-Z0-9_.-]{3,32}$/;
const TOKEN_TTL_MS = 12 * 60 * 60 * 1000;

interface LocalStoredUser {
  id: number;
  username: string;
  displayName: string;
  role: UserRole;
  salt: string;
  passwordHash: string;
  active: boolean;
  tokenVersion: number;
  createdAt: string;
}

interface LocalSession {
  token: string;
  uid: number;
  ver: number;
  exp: number;
}

interface LocalBackupRecord {
  id: string;
  createdAt: string;
  kind: 'auto' | 'manual' | 'pre-restore';
  ordersCount: number;
  customersCount: number;
  expensesCount: number;
  sizeBytes: number;
  snapshot: Partial<ShopSnapshot>;
}

interface LocalStoredNotification {
  id: number;
  orderId: number;
  orderNo: string;
  customerName: string;
  contact: string;
  type: NotificationRecord['type'];
  channel: NotificationRecord['channel'];
  status: NotificationRecord['status'];
  provider: NotificationRecord['provider'];
  errorReason?: string;
  message: string;
  sentBy: string;
  sentAt: string;
}

interface LocalBrowserDb {
  nextUserId: number;
  nextNotifId: number;
  users: LocalStoredUser[];
  sessions: LocalSession[];
  snapshot: Partial<ShopSnapshot> | null;
  notifications: LocalStoredNotification[];
  backups: LocalBackupRecord[];
}

let detectedStaticHost: boolean | null = null;
const localLoginFailures = new Map<string, { count: number; lockedUntil: number }>();

function emptyDb(): LocalBrowserDb {
  return {
    nextUserId: 1,
    nextNotifId: 1,
    users: [],
    sessions: [],
    snapshot: null,
    notifications: [],
    backups: [],
  };
}

function readLocalDb(): LocalBrowserDb {
  try {
    const raw = localStorage.getItem(LOCAL_DB_KEY);
    if (!raw) return emptyDb();
    const parsed = JSON.parse(raw) as Partial<LocalBrowserDb>;
    return {
      nextUserId: typeof parsed.nextUserId === 'number' ? parsed.nextUserId : 1,
      nextNotifId: typeof parsed.nextNotifId === 'number' ? parsed.nextNotifId : 1,
      users: Array.isArray(parsed.users) ? parsed.users : [],
      sessions: Array.isArray(parsed.sessions) ? parsed.sessions : [],
      snapshot: parsed.snapshot && typeof parsed.snapshot === 'object' ? parsed.snapshot : null,
      notifications: Array.isArray(parsed.notifications) ? parsed.notifications : [],
      backups: Array.isArray(parsed.backups) ? parsed.backups : [],
    };
  } catch {
    return emptyDb();
  }
}

function writeLocalDb(db: LocalBrowserDb): void {
  try {
    localStorage.setItem(LOCAL_DB_KEY, JSON.stringify(db));
  } catch {
    // ignore storage quota errors
  }
}

function randomHex(byteLen = 16): string {
  const bytes = new Uint8Array(byteLen);
  if (typeof crypto !== 'undefined' && typeof crypto.getRandomValues === 'function') {
    crypto.getRandomValues(bytes);
  } else {
    for (let i = 0; i < byteLen; i++) {
      bytes[i] = Math.floor(Math.random() * 256);
    }
  }
  return Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
}

async function hashPassword(password: string, salt: string): Promise<string> {
  const input = `${salt}:${password}`;
  if (typeof crypto !== 'undefined' && crypto.subtle && typeof TextEncoder !== 'undefined') {
    const data = new TextEncoder().encode(input);
    const digest = await crypto.subtle.digest('SHA-256', data);
    return Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, '0')).join('');
  }
  let hash = 2166136261;
  for (let i = 0; i < input.length; i++) {
    hash ^= input.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return (hash >>> 0).toString(16).padStart(8, '0');
}

function toPublicUser(u: LocalStoredUser): User {
  return {
    id: u.id,
    username: u.username,
    displayName: u.displayName,
    role: u.role,
    active: u.active,
    createdAt: u.createdAt,
    isEnvManaged: false,
  };
}

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json; charset=utf-8' },
  });
}

function textResponse(status: number, contentType: string, text: string): Response {
  return new Response(text, {
    status,
    headers: { 'Content-Type': contentType },
  });
}

function getAuthToken(init?: RequestInit): string | null {
  if (!init?.headers) return null;
  let auth = '';
  if (init.headers instanceof Headers) {
    auth = init.headers.get('Authorization') || init.headers.get('authorization') || '';
  } else if (Array.isArray(init.headers)) {
    const found = init.headers.find(([k]) => k.toLowerCase() === 'authorization');
    auth = found ? found[1] : '';
  } else {
    const rec = init.headers as Record<string, string>;
    auth = rec.Authorization || rec.authorization || '';
  }
  if (!auth.startsWith('Bearer ')) return null;
  const token = auth.slice(7).trim();
  return token || null;
}

function parseBody(init?: RequestInit): Record<string, unknown> {
  if (typeof init?.body !== 'string' || !init.body.trim()) return {};
  try {
    const parsed = JSON.parse(init.body) as unknown;
    return parsed && typeof parsed === 'object' ? (parsed as Record<string, unknown>) : {};
  } catch {
    return {};
  }
}

function authenticateRequest(db: LocalBrowserDb, init?: RequestInit): LocalStoredUser | null {
  const token = getAuthToken(init);
  if (!token) return null;
  const now = Date.now();
  const session = db.sessions.find((s) => s.token === token && s.exp > now);
  if (!session) return null;
  const user = db.users.find((u) => u.id === session.uid && u.active && u.tokenVersion === session.ver);
  return user || null;
}

function createSession(db: LocalBrowserDb, user: LocalStoredUser): string {
  const now = Date.now();
  db.sessions = db.sessions.filter((s) => s.exp > now);
  const token = `local_${randomHex(24)}`;
  db.sessions.push({
    token,
    uid: user.id,
    ver: user.tokenVersion,
    exp: now + TOKEN_TTL_MS,
  });
  return token;
}

function sqlEsc(val: unknown): string {
  if (val === null || val === undefined) return 'NULL';
  if (typeof val === 'number') return Number.isFinite(val) ? String(val) : '0';
  if (typeof val === 'boolean') return val ? '1' : '0';
  const s = String(val)
    .replace(/\\/g, '\\\\')
    .replace(/\0/g, '\\0')
    .replace(/\n/g, '\\n')
    .replace(/\r/g, '\\r')
    .replace(/'/g, "''");
  return `'${s}'`;
}

function buildLocalSqlDump(db: LocalBrowserDb): string {
  const snap = db.snapshot || {};
  const lines: string[] = [
    '-- AquaCare MySQL Export (Generated from Browser Storage)',
    `-- Exported at: ${new Date().toISOString()}`,
    'CREATE DATABASE IF NOT EXISTS `aquacare_db` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;',
    'USE `aquacare_db`;',
    '',
    `-- Customers: ${Array.isArray(snap.customers) ? snap.customers.length : 0}`,
    `-- Orders: ${Array.isArray(snap.orders) ? snap.orders.length : 0}`,
    `-- Expenses: ${Array.isArray(snap.expenses) ? snap.expenses.length : 0}`,
    '',
    `INSERT INTO shop_state_meta (id, state_json, pricing_json, updated_at) VALUES (1, ${sqlEsc(
      JSON.stringify(snap)
    )}, ${sqlEsc(JSON.stringify(snap.pricing || defaultPricingConfig()))}, ${sqlEsc(
      new Date().toISOString()
    )}) ON DUPLICATE KEY UPDATE state_json = VALUES(state_json), pricing_json = VALUES(pricing_json), updated_at = VALUES(updated_at);`,
  ];
  return lines.join('\n');
}

async function handleLocalApi(path: string, init?: RequestInit): Promise<Response> {
  const cleanPath = path.replace(/^\/+/, '');
  const method = (init?.method || 'GET').toUpperCase();
  const db = readLocalDb();
  const body = parseBody(init);

  if (cleanPath === 'api/auth/status' && method === 'GET') {
    const hasActiveAdmin = db.users.some((u) => u.role === 'Admin' && u.active);
    return jsonResponse(200, { needsSetup: !hasActiveAdmin, envAdminActive: false });
  }

  if (cleanPath === 'api/auth/setup' && method === 'POST') {
    if (db.users.some((u) => u.role === 'Admin' && u.active)) {
      return jsonResponse(409, { error: 'SETUP_ALREADY_COMPLETED' });
    }
    const username = typeof body.username === 'string' ? body.username.trim() : '';
    const displayName = typeof body.displayName === 'string' ? body.displayName.trim() : '';
    const password = typeof body.password === 'string' ? body.password : '';

    if (!USERNAME_RE.test(username)) return jsonResponse(400, { error: 'INVALID_USERNAME' });
    if (!displayName || displayName.length > 60) return jsonResponse(400, { error: 'INVALID_DISPLAY_NAME' });
    if (password.length < 6 || password.length > 128) {
      return jsonResponse(400, { error: 'INVALID_PASSWORD_LENGTH' });
    }

    const salt = randomHex(16);
    const passwordHash = await hashPassword(password, salt);
    const user: LocalStoredUser = {
      id: db.nextUserId++,
      username,
      displayName,
      role: 'Admin',
      salt,
      passwordHash,
      active: true,
      tokenVersion: 1,
      createdAt: new Date().toISOString(),
    };
    db.users.push(user);
    const token = createSession(db, user);
    writeLocalDb(db);
    return jsonResponse(201, { user: toPublicUser(user), token });
  }

  if (cleanPath === 'api/auth/login' && method === 'POST') {
    const username = typeof body.username === 'string' ? body.username.trim() : '';
    const password = typeof body.password === 'string' ? body.password : '';
    const failKey = username.toLowerCase() || '__blank__';
    const now = Date.now();
    const failEntry = localLoginFailures.get(failKey);
    if (failEntry && now < failEntry.lockedUntil) {
      return jsonResponse(429, {
        error: 'TOO_MANY_ATTEMPTS',
        retryAfterMs: failEntry.lockedUntil - now,
      });
    }

    const user = db.users.find((u) => u.username.toLowerCase() === username.toLowerCase());
    if (!user) {
      const nextCount = (failEntry?.count || 0) + 1;
      if (nextCount >= 5) {
        localLoginFailures.set(failKey, { count: 0, lockedUntil: now + 5000 });
        return jsonResponse(429, { error: 'TOO_MANY_ATTEMPTS', retryAfterMs: 5000 });
      }
      localLoginFailures.set(failKey, { count: nextCount, lockedUntil: 0 });
      return jsonResponse(401, { error: 'INVALID_CREDENTIALS' });
    }

    if (!user.active) {
      return jsonResponse(403, { error: 'ACCOUNT_DISABLED' });
    }

    const expectedHash = await hashPassword(password, user.salt);
    if (expectedHash !== user.passwordHash) {
      const nextCount = (failEntry?.count || 0) + 1;
      if (nextCount >= 5) {
        localLoginFailures.set(failKey, { count: 0, lockedUntil: now + 5000 });
        return jsonResponse(429, { error: 'TOO_MANY_ATTEMPTS', retryAfterMs: 5000 });
      }
      localLoginFailures.set(failKey, { count: nextCount, lockedUntil: 0 });
      return jsonResponse(401, { error: 'INVALID_CREDENTIALS' });
    }

    localLoginFailures.delete(failKey);
    const token = createSession(db, user);
    writeLocalDb(db);
    return jsonResponse(200, { user: toPublicUser(user), token });
  }

  if (cleanPath === 'api/auth/logout' && method === 'POST') {
    const token = getAuthToken(init);
    if (token) {
      db.sessions = db.sessions.filter((s) => s.token !== token);
      writeLocalDb(db);
    }
    return jsonResponse(200, { ok: true });
  }

  const authUser = authenticateRequest(db, init);
  if (!authUser) {
    return jsonResponse(401, { error: 'UNAUTHORIZED' });
  }

  if (cleanPath === 'api/auth/me' && method === 'GET') {
    return jsonResponse(200, { user: toPublicUser(authUser) });
  }

  if (cleanPath === 'api/auth/change-password' && method === 'POST') {
    const currentPassword = typeof body.currentPassword === 'string' ? body.currentPassword : '';
    const newPassword = typeof body.newPassword === 'string' ? body.newPassword : '';
    const currentHash = await hashPassword(currentPassword, authUser.salt);
    if (currentHash !== authUser.passwordHash) {
      return jsonResponse(400, { error: 'INVALID_CURRENT_PASSWORD' });
    }
    if (newPassword.length < 6 || newPassword.length > 128) {
      return jsonResponse(400, { error: 'INVALID_PASSWORD_LENGTH' });
    }
    const newSalt = randomHex(16);
    authUser.salt = newSalt;
    authUser.passwordHash = await hashPassword(newPassword, newSalt);
    authUser.tokenVersion += 1;
    const token = createSession(db, authUser);
    writeLocalDb(db);
    return jsonResponse(200, { token, user: toPublicUser(authUser) });
  }

  if (cleanPath === 'api/shop/state' && method === 'GET') {
    return jsonResponse(200, { engine: 'sqlite', snapshot: db.snapshot });
  }

  if (cleanPath === 'api/shop/state' && method === 'PUT') {
    db.snapshot = body as Partial<ShopSnapshot>;
    writeLocalDb(db);
    return jsonResponse(200, { ok: true });
  }

  if (cleanPath === 'api/sms/status' && method === 'GET') {
    return jsonResponse(200, { provider: 'none', configured: false, senderLabel: '' });
  }

  if (cleanPath === 'api/notifications' && method === 'GET') {
    return jsonResponse(200, { notifications: db.notifications });
  }

  if (cleanPath === 'api/sms/send' && method === 'POST') {
    const mode = body.mode === 'PHONE_SMS' ? 'PHONE_SMS' : 'LOG_ONLY';
    const rec: LocalStoredNotification = {
      id: db.nextNotifId++,
      orderId: Number(body.orderId) || 0,
      orderNo: String(body.orderNo || ''),
      customerName: String(body.customerName || ''),
      contact: String(body.to || ''),
      type:
        body.type === 'PICKUP_REMINDER' || body.type === 'DELIVERY_UPDATE'
          ? body.type
          : 'READY_FOR_PICKUP',
      channel: mode,
      status: mode === 'PHONE_SMS' ? 'OPENED_IN_PHONE' : 'LOGGED',
      provider: 'none',
      message: String(body.message || ''),
      sentBy: authUser.displayName,
      sentAt: new Date().toISOString(),
    };
    db.notifications = [rec, ...db.notifications].slice(0, 300);
    writeLocalDb(db);
    return jsonResponse(201, { ok: true, notification: rec });
  }

  if (authUser.role !== 'Admin') {
    return jsonResponse(403, { error: 'FORBIDDEN' });
  }

  if (cleanPath === 'api/users' && method === 'GET') {
    return jsonResponse(200, { users: db.users.map(toPublicUser) });
  }

  if (cleanPath === 'api/users' && method === 'POST') {
    const username = typeof body.username === 'string' ? body.username.trim() : '';
    const displayName = typeof body.displayName === 'string' ? body.displayName.trim() : '';
    const password = typeof body.password === 'string' ? body.password : '';
    const role: UserRole = body.role === 'Admin' ? 'Admin' : 'Staff';

    if (!USERNAME_RE.test(username)) return jsonResponse(400, { error: 'INVALID_USERNAME' });
    if (!displayName || displayName.length > 60) return jsonResponse(400, { error: 'INVALID_DISPLAY_NAME' });
    if (password.length < 6 || password.length > 128) {
      return jsonResponse(400, { error: 'INVALID_PASSWORD_LENGTH' });
    }
    if (db.users.some((u) => u.username.toLowerCase() === username.toLowerCase())) {
      return jsonResponse(409, { error: 'USERNAME_TAKEN' });
    }

    const salt = randomHex(16);
    const passwordHash = await hashPassword(password, salt);
    const created: LocalStoredUser = {
      id: db.nextUserId++,
      username,
      displayName,
      role,
      salt,
      passwordHash,
      active: true,
      tokenVersion: 1,
      createdAt: new Date().toISOString(),
    };
    db.users.push(created);
    writeLocalDb(db);
    return jsonResponse(201, { user: toPublicUser(created) });
  }

  const userMatch = /^api\/users\/(\d+)$/.exec(cleanPath);
  if (userMatch) {
    const targetId = Number(userMatch[1]);
    const target = db.users.find((u) => u.id === targetId);
    if (!target) return jsonResponse(404, { error: 'USER_NOT_FOUND' });

    if (method === 'PATCH') {
      if (typeof body.active === 'boolean') {
        if (!body.active && target.id === authUser.id) {
          return jsonResponse(400, { error: 'CANNOT_DISABLE_SELF' });
        }
        if (
          !body.active &&
          target.role === 'Admin' &&
          db.users.filter((u) => u.role === 'Admin' && u.active).length <= 1
        ) {
          return jsonResponse(400, { error: 'LAST_ADMIN_REQUIRED' });
        }
        target.active = body.active;
      }
      if (body.role === 'Admin' || body.role === 'Staff') {
        if (
          target.role === 'Admin' &&
          body.role === 'Staff' &&
          db.users.filter((u) => u.role === 'Admin' && u.active).length <= 1
        ) {
          return jsonResponse(400, { error: 'LAST_ADMIN_REQUIRED' });
        }
        target.role = body.role;
      }
      if (typeof body.password === 'string' && body.password.length > 0) {
        if (body.password.length < 6 || body.password.length > 128) {
          return jsonResponse(400, { error: 'INVALID_PASSWORD_LENGTH' });
        }
        const salt = randomHex(16);
        target.salt = salt;
        target.passwordHash = await hashPassword(body.password, salt);
        target.tokenVersion += 1;
      }
      writeLocalDb(db);
      return jsonResponse(200, { user: toPublicUser(target) });
    }

    if (method === 'DELETE') {
      if (target.id === authUser.id) {
        return jsonResponse(400, { error: 'CANNOT_DELETE_SELF' });
      }
      if (
        target.role === 'Admin' &&
        db.users.filter((u) => u.role === 'Admin' && u.active).length <= 1
      ) {
        return jsonResponse(400, { error: 'LAST_ADMIN_REQUIRED' });
      }
      db.users = db.users.filter((u) => u.id !== target.id);
      writeLocalDb(db);
      return jsonResponse(200, { ok: true });
    }
  }

  const mapBackupMeta = (b: LocalBackupRecord) => ({
    id: b.id,
    createdAt: b.createdAt,
    kind: b.kind,
    ordersCount: b.ordersCount,
    customersCount: b.customersCount,
    expensesCount: b.expensesCount,
    sizeBytes: b.sizeBytes,
  });

  if (cleanPath === 'api/database/backups' && method === 'GET') {
    return jsonResponse(200, { backups: db.backups.map(mapBackupMeta) });
  }

  if (cleanPath === 'api/database/backups' && method === 'POST') {
    const snap = (body.snapshot as Partial<ShopSnapshot>) || db.snapshot || {};
    const serialized = JSON.stringify(snap);
    const entry: LocalBackupRecord = {
      id: `backup-manual-${Date.now()}.json`,
      createdAt: new Date().toISOString(),
      kind: 'manual',
      ordersCount: Array.isArray(snap.orders) ? snap.orders.length : 0,
      customersCount: Array.isArray(snap.customers) ? snap.customers.length : 0,
      expensesCount: Array.isArray(snap.expenses) ? snap.expenses.length : 0,
      sizeBytes: serialized.length,
      snapshot: snap,
    };
    db.backups = [entry, ...db.backups].slice(0, 15);
    writeLocalDb(db);
    return jsonResponse(201, { ok: true, backups: db.backups.map(mapBackupMeta) });
  }

  const downloadMatch = /^api\/database\/backups\/([^/]+)\/download$/.exec(cleanPath);
  if (downloadMatch && method === 'GET') {
    const id = decodeURIComponent(downloadMatch[1]);
    const found = db.backups.find((b) => b.id === id);
    if (!found) return jsonResponse(404, { error: 'BACKUP_NOT_FOUND' });
    return textResponse(
      200,
      'application/json; charset=utf-8',
      JSON.stringify({ id: found.id, createdAt: found.createdAt, snapshot: found.snapshot }, null, 2)
    );
  }

  const restoreMatch = /^api\/database\/backups\/([^/]+)\/restore$/.exec(cleanPath);
  if (restoreMatch && method === 'POST') {
    const id = decodeURIComponent(restoreMatch[1]);
    const found = db.backups.find((b) => b.id === id);
    if (!found) return jsonResponse(404, { error: 'BACKUP_NOT_FOUND' });
    db.snapshot = found.snapshot;
    writeLocalDb(db);
    return jsonResponse(200, {
      ok: true,
      snapshot: found.snapshot,
      backups: db.backups.map(mapBackupMeta),
    });
  }

  if (cleanPath === 'api/database/backups/import' && method === 'POST') {
    const snap = ((body.snapshot as Partial<ShopSnapshot>) || body) as Partial<ShopSnapshot>;
    db.snapshot = snap;
    writeLocalDb(db);
    return jsonResponse(200, {
      ok: true,
      snapshot: snap,
      backups: db.backups.map(mapBackupMeta),
    });
  }

  if (cleanPath === 'api/database/export-sql' && method === 'GET') {
    return textResponse(200, 'application/sql; charset=utf-8', buildLocalSqlDump(db));
  }

  if (cleanPath === 'api/database/export-xampp-zip' && method === 'GET') {
    return jsonResponse(400, { error: 'XAMPP_BUNDLE_REQUIRES_NODE_SERVER' });
  }

  return jsonResponse(404, { error: 'NOT_FOUND' });
}

export async function apiFetch(path: string, init?: RequestInit): Promise<Response> {
  if (detectedStaticHost === true) {
    return handleLocalApi(path, init);
  }

  try {
    const resp = await fetch(path, init);
    const contentType = (resp.headers.get('content-type') || '').toLowerCase();
    const isBinarySqlOrZip =
      path.includes('export-sql') ||
      path.includes('export-xampp-zip') ||
      path.endsWith('/download');

    const looksLikeStaticFallback =
      resp.status === 404 ||
      resp.status === 405 ||
      contentType.includes('text/html') ||
      (!isBinarySqlOrZip && !contentType.includes('application/json'));

    if (looksLikeStaticFallback) {
      detectedStaticHost = true;
      return handleLocalApi(path, init);
    }

    detectedStaticHost = false;
    return resp;
  } catch {
    if (detectedStaticHost === true) {
      return handleLocalApi(path, init);
    }
    throw new Error('NETWORK_ERROR');
  }
}
