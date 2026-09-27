FROM nginx:1.28-alpine
COPY frontend/admin-management/dist/ /usr/share/nginx/html/
COPY deploy/admin-web.conf /etc/nginx/conf.d/default.conf
