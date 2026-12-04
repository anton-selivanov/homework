# Homework Frontend - Multi-stage Dockerfile
# Stage 1: Build with Node (full dependencies for build)
FROM node:20-alpine AS build

WORKDIR /app

# Copy package files for layer caching
COPY package.json package-lock.json ./

# Install ALL dependencies (build requires tsc/vite, not just production)
RUN npm ci && npx tsc --version

# Copy source code
COPY . .

# Build production bundle
# VITE_API_URL is resolved at nginx proxy level, not build time
ENV VITE_API_URL=/api
RUN npm run build

# Stage 2: Nginx serve stage
FROM nginx:alpine

# Remove default nginx config
RUN rm /etc/nginx/conf.d/default.conf

# Copy custom nginx config
COPY nginx.conf /etc/nginx/conf.d/default.conf

# Copy built static files from build stage
COPY --from=build /app/dist /usr/share/nginx/html

# Create nginx cache directories
RUN mkdir -p /var/cache/nginx /var/lib/nginx/body && \
    chown -R nginx:nginx /var/cache/nginx /var/lib/nginx /usr/share/nginx/html

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]
