# Isolated defensive Java static analysis container (SpotBugs + Find Security Bugs, PMD, Checkstyle, Semgrep).
# Build separately when enabling defensive scanning; runtime jobs never download rules or plugins.
FROM eclipse-temurin:21-jdk-alpine

ARG SPOTBUGS_VERSION=4.8.6
ARG FINDBUGS_SEC_VERSION=1.13.0
ARG PMD_VERSION=7.7.0
ARG CHECKSTYLE_VERSION=10.20.2

RUN apk add --no-cache curl unzip python3 py3-pip jq \
    && addgroup -g 1002 -S scanner && adduser -u 1002 -S -G scanner scanner \
    && mkdir -p /opt/scanners /work && chown -R scanner:scanner /work

# NOTE: Pinning and checksum verification required before production deployment.
# Install SpotBugs + Find Security Bugs
RUN curl -fsSL "https://github.com/spotbugs/spotbugs/releases/download/${SPOTBUGS_VERSION}/spotbugs-${SPOTBUGS_VERSION}.zip" -o /tmp/sb.zip \
    && unzip -q /tmp/sb.zip -d /opt/scanners && rm /tmp/sb.zip \
    && curl -fsSL "https://repo1.maven.org/maven2/com/h3xstream/findsecbugs/findsecbugs-plugin/${FINDBUGS_SEC_VERSION}/findsecbugs-plugin-${FINDBUGS_SEC_VERSION}.jar" \
       -o "/opt/scanners/spotbugs-${SPOTBUGS_VERSION}/plugin/findsecbugs-plugin-${FINDBUGS_SEC_VERSION}.jar"

# Install PMD
RUN curl -fsSL "https://github.com/pmd/pmd/releases/download/pmd_releases%2F${PMD_VERSION}/pmd-dist-${PMD_VERSION}-bin.zip" -o /tmp/pmd.zip \
    && unzip -q /tmp/pmd.zip -d /opt/scanners && rm /tmp/pmd.zip

# Install Checkstyle
RUN curl -fsSL "https://github.com/checkstyle/checkstyle/releases/download/checkstyle-${CHECKSTYLE_VERSION}/checkstyle-${CHECKSTYLE_VERSION}-all.jar" \
       -o /opt/scanners/checkstyle.jar

COPY --chown=scanner:scanner run-scan.sh /opt/scanners/run-scan.sh
RUN chmod +x /opt/scanners/run-scan.sh

USER 1002:1002
WORKDIR /work
ENTRYPOINT ["/opt/scanners/run-scan.sh"]
