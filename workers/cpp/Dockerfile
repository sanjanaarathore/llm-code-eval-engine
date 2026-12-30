FROM alpine:3.20

RUN apk add --no-cache g++ python3 musl-dev \
    && addgroup -g 1001 -S sandbox && adduser -u 1001 -S -G sandbox sandbox \
    && mkdir -p /work && chown sandbox:sandbox /work

COPY --chown=sandbox:sandbox runner.py /app/runner.py

USER 1001:1001
WORKDIR /app
EXPOSE 8092

CMD ["python3", "/app/runner.py"]
