# Built from backend/services (see docker-compose.yml) so the shared module is included.
FROM node:20-alpine
WORKDIR /app/posts
COPY posts/package*.json ./
RUN npm ci && test -x node_modules/.bin/tsx
COPY posts/tsconfig.json ./
COPY posts/src ./src
COPY shared /app/shared
ENV DATA_FILE=/data/db.json
EXPOSE 8083
CMD ["npm", "start"]
