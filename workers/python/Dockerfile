FROM python:3.12-alpine3.20

RUN addgroup -g 1001 -S sandbox && adduser -u 1001 -S -G sandbox sandbox \
    && mkdir -p /work && chown sandbox:sandbox /work

COPY --chown=sandbox:sandbox runner.py /app/runner.py

USER 1001:1001
WORKDIR /app
EXPOSE 8091

CMD ["python3", "/app/runner.py"]
