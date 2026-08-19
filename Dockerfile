# Symbolism has no dependencies, so the image is just Python and the source.
FROM python:3.12-slim

WORKDIR /app
COPY symbolism/ ./symbolism/

# The journal belongs on a mounted volume; a container's own disk is usually
# wiped on redeploy.
ENV SYMBOLISM_DB=/data/symbolism.db
VOLUME ["/data"]

EXPOSE 8733

# Bound to every interface because the host's router needs to reach it. Set
# SYMBOLISM_PASSWORD, or the app will refuse to start - which is the point.
CMD ["python3", "symbolism/app.py", "--host", "0.0.0.0", "--port", "8733"]
