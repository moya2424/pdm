# Built from backend/services (see docker-compose.yml) so the shared module is included.
FROM node:20-alpine
WORKDIR /app/trails
COPY trails/package*.json ./
RUN npm ci && test -x node_modules/.bin/tsx
COPY trails/tsconfig.json ./
COPY trails/src ./src
COPY shared /app/shared
ENV DATA_FILE=/data/db.json
EXPOSE 8082
CMD ["npm", "start"]
