FROM node:22-alpine AS web-build
WORKDIR /app/web
COPY web/package*.json ./
RUN npm ci
COPY web/ ./
ENV VITE_API_MODE=true
RUN npm run build

FROM node:22-alpine AS api-build
WORKDIR /app/backend
COPY backend/package*.json ./
RUN npm ci
COPY backend/ ./
RUN npm run build

FROM node:22-alpine
WORKDIR /app/backend
COPY --from=api-build /app/backend ./
COPY --from=web-build /app/web/dist /app/web/dist
ENV HOST=0.0.0.0
ENV PORT=4000
EXPOSE 4000
CMD ["sh", "-c", "node dist/migrate.js && node dist/server.js"]
