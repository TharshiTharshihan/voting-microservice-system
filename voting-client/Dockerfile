# Stage 1: build the website. The service addresses are built into the files,
# so they're passed in as build arguments.
FROM node:20-alpine AS build
WORKDIR /app

ARG VITE_AUTH_URL=http://localhost:8081
ARG VITE_VOTING_URL=http://localhost:8082
ENV VITE_AUTH_URL=$VITE_AUTH_URL VITE_VOTING_URL=$VITE_VOTING_URL

COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

# Stage 2: serve the built files with nginx.
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
