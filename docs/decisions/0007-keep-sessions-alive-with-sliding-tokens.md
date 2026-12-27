---
status: proposed
date: 2026-07-23
decision-makers: the owner
---

# Keep sessions alive with sliding tokens

## Context and problem statement

The API serves an Android app and a web site, and both have to say who calls. The app stores what it receives and sends it with each request; the web site runs in a browser, where a token that scripts can read is exposed to any injected script. Members read for weeks on the same phone and should not have to sign in again while they keep using the app. A password change, or a deleted account, has to end every session at once. The question was what a session is, how it lasts and how it ends.

## Considered options

- Server sessions in a table or in Spring Session, looked up on every request.
- A short access token with a long refresh token, renewed through an endpoint of its own.
- One signed token whose life slides with use, sent as a header by the app and as a cookie by the web site, revoked per account.

## Decision outcome

Chosen option: "one signed token whose life slides with use", because it needs no session store and no refresh endpoint, and the same token serves both clients.

The API signs a JWT (HS256) with `JWT_SECRET`, and the sign-in returns it in the body for the app and in an httpOnly cookie for the web site. Each request is authenticated from the `Authorization: Bearer` header first, then from the cookie. Past half its life, the next request receives a fresh token, in the `X-Refreshed-Token` header and in a refreshed cookie. The lifetime, seven days by default, therefore measures inactivity rather than the length of a session.

A token carries the `sessions_valid_from` moment of its account when it was issued, and is refused once the account has moved that moment. A password change moves it, which signs every other device out and hands the caller a new token; a deleted account refuses all its tokens. The cookie is `Secure` by default in Compose, and its `SameSite` attribute, `Lax` by default, limits cross-site requests in place of CSRF tokens.

### Consequences

- Good, because an active member stays signed in, and only a whole lifetime of silence signs one out.
- Good, because the API keeps no session state.
- Good, because the token of the web site never reaches a script.
- Bad, because signing out drops the token on one device only: elsewhere it stays valid until it expires or the account ends its sessions.
- Bad, because revocation works per account, so the session of a single lost device cannot be ended alone.
- Bad, because replacing `JWT_SECRET` signs every member out.

### Confirmation

`AuthenticationGateTest` checks the end of the sessions of an account through the security chain and the database. `JwtAuthenticationFilterTest`, `SessionJwtValidatorTest` and `TokenServiceTest` cover the renewal, the refusal and the two transports.

## More information

The JWT with its cookie and its header dates from 2026-07-23, the renewal through `X-Refreshed-Token` from 2026-08-13, and the revocation from 2026-12-06, with `db/migrations/2026-12-08_17_session_validity.sql` and the `Secure` cookie by default. [Security and privacy](../architecture/security.md) describes the sessions and the sign-in limits.
