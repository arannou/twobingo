# Frontend image (TB-18): the Vue app is built with Vite, then served by nginx.
# Build: docker build -t twobingo-frontend ./frontend   (or use docker compose, see docs/technical/deployment.md)

# 1. Build the static files
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

# 2. Serve them
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
