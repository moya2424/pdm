FROM node:20-alpine
WORKDIR /app
COPY package*.json ./
RUN npm ci && test -x node_modules/.bin/tsx
COPY tsconfig.json ./
COPY src ./src
EXPOSE 8080
CMD ["npm", "start"]
