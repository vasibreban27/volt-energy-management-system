FROM node:22-alpine AS build

WORKDIR /app
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci
COPY . .
ARG VITE_GOOGLE_AUTH_BASE_URL=http://localhost:8083
ENV VITE_API_BASE_URL=""
ENV VITE_GOOGLE_AUTH_BASE_URL=$VITE_GOOGLE_AUTH_BASE_URL
RUN npm run build

FROM nginx:stable-alpine

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
