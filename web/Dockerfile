# The static app, served by nginx; TODORANT_API (the backend URL) is applied at start by docker-entrypoint.sh
FROM --platform=$BUILDPLATFORM node:22-slim@sha256:bb1bfa8eeb0ecbb463fc52f1b689d147b73f53cc57ab6cf0d22eb27504e27070 AS build
WORKDIR /web
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
# vite doesn't type check, so tsc does. nginx's workers can only serve world-readable files, whatever the checkout's umask was
RUN npx tsc -p . && npm run build && chmod -R a+rX dist

FROM nginx:alpine@sha256:15306c4d74667b1bc983f3683fd35331b2eceb1325c860df6905b568b3a0ebbb
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --chmod=755 docker-entrypoint.sh /docker-entrypoint.d/40-todorant.sh
COPY --from=build /web/dist /usr/share/nginx/html
