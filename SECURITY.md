# Security Policy

## Reporting a Vulnerability

If you discover a security issue in this repository, please **do not** open a public issue. Instead, contact the maintainers privately.

- Email: Homework@users.noreply.github.com
- Or open a private discussion via GitHub if available.

We aim to respond within 72 hours and will work with you to address the issue before any public disclosure.

## Security Practices

- **Secrets:** This project never commits secrets. `.env` files, private seeders, and local deployment configs are excluded via `.gitignore`.
  - `.env.example` is the only environment template tracked.
  - Private seeders live under `backend/src/main/resources/seed/private/` and `backend/data/` – both are ignored.
- **Passwords:** Passwords are stored using BCrypt. Never commit password hashes or real credentials.
- **JWT:** `JWT_SECRET` must be generated per-environment with `openssl rand -hex 32`. Never reuse secrets across environments.
- **Seeders:** Public seeders are under `backend/src/main/resources/seed/public/`. Do not commit personal accounts or real emails to public seeders.

## Supported Versions

Only the latest main branch is actively supported for security updates.

## Disclosure Timeline

1. Report privately
2. Acknowledge within 72h
3. Triage and fix
4. Public disclosure after fix is released

Thank you for helping keep this project safe.
