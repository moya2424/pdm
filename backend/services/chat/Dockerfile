# Built from backend/services (see docker-compose.yml) so the shared module is included.
FROM node:20-alpine
WORKDIR /app/chat
COPY chat/package*.json ./
RUN npm ci && test -x node_modules/.bin/tsx
COPY chat/tsconfig.json ./
COPY chat/src ./src
COPY shared /app/shared
ENV DATA_FILE=/data/db.json
EXPOSE 8084
CMD ["npm", "start"]
