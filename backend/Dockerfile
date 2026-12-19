FROM node:22-alpine
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY tsconfig.json ./
COPY src ./src
COPY migrations ./migrations
RUN npm run build
ENV HOST=0.0.0.0
EXPOSE 4000
CMD ["sh", "-c", "npm run migrate && npm start"]
