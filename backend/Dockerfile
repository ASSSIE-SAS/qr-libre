# syntax=docker/dockerfile:1

# Build the API binary only (parse_eml stays a local tool).
FROM rust:1-slim AS build
WORKDIR /app
COPY Cargo.toml Cargo.lock ./
COPY src ./src
RUN cargo build --release --locked --bin qr-libre-api

# Minimal runtime.
FROM debian:bookworm-slim
RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates \
    && rm -rf /var/lib/apt/lists/*
COPY --from=build /app/target/release/qr-libre-api /usr/local/bin/qr-libre-api
EXPOSE 3000
ENV QR_LIBRE_BIND=0.0.0.0:3000
ENTRYPOINT ["qr-libre-api"]
