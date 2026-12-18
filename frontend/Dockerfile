FROM node:22-alpine AS build

WORKDIR /app
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci
COPY . .
# The public origin for Google sign-in is compiled into the bundle, so it must be passed explicitly.
ARG VITE_GOOGLE_AUTH_BASE_URL
ENV VITE_API_BASE_URL=""
ENV VITE_GOOGLE_AUTH_BASE_URL=$VITE_GOOGLE_AUTH_BASE_URL
RUN test -n "$VITE_GOOGLE_AUTH_BASE_URL" || (echo "Set the VITE_GOOGLE_AUTH_BASE_URL build argument" >&2 && exit 1)
RUN npm run build

FROM nginx:stable-alpine

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY security-headers.conf /etc/nginx/snippets/security-headers.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
HEALTHCHECK --interval=10s --timeout=3s --retries=5 CMD wget -qO- http://127.0.0.1/health || exit 1
