# Description

## As

Product Owner

## I want

a functional backend base

## So that

the project can start

# Technical details

Use tech stack and architecture as defined in documentation

# Acceptance criterias

- Backend compiles, build and run without errors.
- Endpoints (defined below) are implemented and have tests
- Health check response has code http 200

## API Endpoints

### Health Check
```
GET /api/twobingo/health
```
### User Endpoints
```
GET /api/twobingo/users
GET /api/twobingo/users/{id}
GET /api/twobingo/users/username/{username}
POST /api/twobingo/users
PUT /api/twobingo/users/{id}
DELETE /api/twobingo/users/{id}
GET /api/twobingo/users/{userId}/created-grids
GET /api/twobingo/users/{userId}/participating-grids
```
### Grid Endpoints
```
GET /api/twobingo/grids
GET /api/twobingo/grids/{id}
POST /api/twobingo/grids
PUT /api/twobingo/grids/{id}
DELETE /api/twobingo/grids/{id}
GET /api/twobingo/grids/{gridId}/cells
GET /api/twobingo/grids/{gridId}/users
```
