# Auth UI (`components/auth/`)

The login screen and the two role gates. Auth **state** lives in
`context/UserProvider`; permission rules live in `domain/permissions.ts` —
these components are pure UI.

## Files

| File              | Role                                                                                                                                     |
| ----------------- | ---------------------------------------------------------------------------------------------------------------------------------------- |
| `AuthGate.tsx`    | Top-level gate: no user → `Login`; user present → `AppShell` (the routed shell).                                                         |
| `Login.tsx`       | The username/password form; drives the provider's `login` via its `onLogin` prop; surfaces errors with `InlineBanner`.                   |
| `RequireRole.tsx` | Route guard: renders `children` only when `hasRole(user, role)`, otherwise redirects home. Keeps the `AppShell` route table declarative. |

## Invariants

- **No auth logic here.** Session state lives in `context/`; role comparisons
  live in `domain/permissions.ts` — don't inline `role === 'EDITOR'` checks.
- Unauthenticated visitors see nothing but `Login` (see `AGENTS.md` →
  Access Control Matrix).

## Pointers

- Session storage + JWT attach: `api/session.ts`, `api/http.ts`.
- The login/logout state the `Login` form drives: `context/UserProvider.tsx`.
