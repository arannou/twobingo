# TBBUG-004 Missing or invalid token answers 403 instead of 401

**Status**: Fixed (2026-12-14)

## Found
Review of TB-09 / TB-13 (decision log 2026-12-03 22:48).

## Problem
When a protected endpoint is called without a token, or with an unknown token, the Spring Security filter
answered **403 Forbidden**. 403 means "you are known but not allowed"; a missing or bad token is **401 Unauthorized**.
The frontend cannot tell "log in again" from "not allowed".

## Steps
1. `GET /api/twobingo/grids/user` without `Authorization` header.
2. Result: 403. Expected: 401.

## Fix
`SecurityConfig` uses an `HttpStatusEntryPoint(UNAUTHORIZED)` as authentication entry point.
Tests: `TwobingoControllerTest.protectedEndpoint_withoutValidToken_isUnauthorized`,
`TwobingoControllerTest.login_validateToken_logout_flow`.
