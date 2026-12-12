# Built from backend/services (see docker-compose.yml) so the shared module is included.
FROM node:20-alpine
WORKDIR /app/stats
COPY stats/package*.json ./
RUN npm ci && test -x node_modules/.bin/tsx
COPY stats/tsconfig.json ./
COPY stats/src ./src
COPY shared /app/shared
ENV DATA_FILE=/data/db.json
EXPOSE 8086
CMD ["npm", "start"]
