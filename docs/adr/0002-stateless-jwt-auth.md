# ADR 0002: Stateless JWT authentication with role claims

Status: accepted (6 Nov 2026)

## Decision
Login returns a signed JWT (HS256, 2 hours). The role is a claim; Spring Security maps it to `ROLE_*`
authorities. URL rules live in `SecurityConfig`, ownership checks live in services. The SPA keeps the
token in `sessionStorage` and sends it in the `Authorization` header.

## Consequences
+ No server-side session state; the same API serves the web UI and the technician's phone view.
+ No CSRF surface, because no cookies are used for authentication.
- A token cannot be revoked before it expires (acceptable with a short lifetime; a deny-list is possible later).
- `sessionStorage` is readable by injected scripts (XSS). Mitigation: React escaping, no `dangerouslySetInnerHTML`,
  a strict Content-Security-Policy on the reverse proxy.

## Alternatives considered
Server-side sessions with cookies (needs CSRF protection and sticky or shared sessions);
httpOnly-cookie JWT (better against XSS, brings CSRF back).
