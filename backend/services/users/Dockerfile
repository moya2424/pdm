# Built from backend/services (see docker-compose.yml) so the shared module is included.
FROM node:20-alpine
WORKDIR /app/users
COPY users/package*.json ./
RUN npm ci && test -x node_modules/.bin/tsx
COPY users/tsconfig.json ./
COPY users/src ./src
COPY shared /app/shared
ENV DATA_FILE=/data/db.json
EXPOSE 8081
CMD ["npm", "start"]
