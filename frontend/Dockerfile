# 前端镜像：Node 构建 + Nginx 托管，/api 反代到 app:8080
# 构建上下文是仓库根目录：docker build -f frontend/Dockerfile .
FROM node:20-alpine AS build
WORKDIR /build
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM nginx:1.27-alpine
COPY deploy/nginx.docker.conf /etc/nginx/conf.d/default.conf
COPY --from=build /build/dist /usr/share/nginx/html
EXPOSE 80
