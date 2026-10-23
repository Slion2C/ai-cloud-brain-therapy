FROM nginx:1.28-alpine
ARG BUILD_COMMIT=unknown
ARG BUILD_TIME=unknown
ARG MODEL_MANIFEST_SHA=unknown
ARG RULESET_VERSION=unknown
ARG INDEX_VERSION=unknown
LABEL org.opencontainers.image.revision="$BUILD_COMMIT" \
      org.opencontainers.image.created="$BUILD_TIME" \
      io.cloudbrain.model-manifest-sha="$MODEL_MANIFEST_SHA" \
      io.cloudbrain.ruleset-version="$RULESET_VERSION" \
      io.cloudbrain.index-version="$INDEX_VERSION"
# The public entry point is the LandingPage. Keep the management SPA under
# /admin/ so both frontends can share the same public port and API proxy.
COPY frontend/landing-page/dist/ /usr/share/nginx/html/
COPY frontend/admin-management/dist/ /usr/share/nginx/html/admin/
COPY frontend/ai-cloud-brain-therapy/dist/ /usr/share/nginx/html/patient/
COPY frontend/doctor-workstation/dist/ /usr/share/nginx/html/doctor/
# File synchronization tools can preserve restrictive source modes (for
# example, a 700 assets directory). Normalize the published SPA tree so the
# unprivileged nginx worker can read every asset in a container build.
RUN find /usr/share/nginx/html -type d -exec chmod 755 {} + \
    && find /usr/share/nginx/html -type f -exec chmod 644 {} +
COPY deploy/admin-web.conf /etc/nginx/conf.d/default.conf
COPY deploy/admin-web.locations.conf /etc/nginx/snippets/cloudbrain-locations.conf
