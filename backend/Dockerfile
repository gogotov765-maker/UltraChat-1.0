FROM node:22-bookworm-slim
WORKDIR /app
COPY package.json package-lock.json* ./
RUN npm install --omit=dev
COPY src ./src
ENV DB_PATH=/app/data/ultrachat.db
VOLUME /app/data
EXPOSE 8080
CMD ["node", "src/index.js"]
