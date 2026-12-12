# Built from backend/services (see docker-compose.yml) so the shared module is included.
FROM node:20-alpine
WORKDIR /app/notifications
COPY notifications/package*.json ./
RUN npm ci && test -x node_modules/.bin/tsx
COPY notifications/tsconfig.json ./
COPY notifications/src ./src
COPY shared /app/shared
ENV DATA_FILE=/data/db.json
EXPOSE 8085
CMD ["npm", "start"]
