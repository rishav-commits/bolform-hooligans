FROM node:20-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --production --ignore-scripts
COPY . .

FROM node:20-alpine
RUN addgroup -g 1001 -S bolform && adduser -u 1001 -S bolform -G bolform
WORKDIR /app
COPY --from=build --chown=bolform:bolform /app .
USER bolform
EXPOSE 3000
HEALTHCHECK --interval=30s CMD wget -q -O /dev/null http://localhost:3000/ || exit 1
CMD ["node", "server.js"]
