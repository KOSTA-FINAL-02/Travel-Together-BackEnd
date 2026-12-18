# PostgreSQL 18 + pgvector + PostGIS, for the machine that builds the place data (compose.ingest.yml).
# Teammates keep using compose.yml (pgvector only). PostGIS comes from the PGDG apt repository that the
# base image already configures, so it works on both amd64 and arm64.
FROM pgvector/pgvector:pg18

RUN apt-get update \
	&& apt-get install -y --no-install-recommends postgresql-18-postgis-3 \
	&& rm -rf /var/lib/apt/lists/*
