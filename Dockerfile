# Stages: poms (the POMs alone, for the cache of the libraries), builder (the platform from the submodule llm-vaadin-commons
# and the WAR), extensions-build and extensions (the extensions that come with nomd, as JARs; see
# docker-compose.extensions.yml) and runtime (the image, the default target, so it must stay the last stage).

# Only the POMs of the reactor (the parent, the platform and its protocol, the extensions of the submodule
# llm-vaadin-commons-extensions, nomd's protocol and the application), in their folders: the builder downloads the libraries
# of all of them before it copies any source, so that layer is rebuilt only when a POM changes. A COPY can't keep the
# folders of a wildcard without BuildKit, hence a stage of its own; its result is the same files as long as the POMs are the
# same, so the COPY --from below stays cached. The submodules must be checked out (git submodule update --init).
FROM alpine:3 AS poms

COPY pom.xml /build/pom.xml
COPY llm-vaadin-commons /build/llm-vaadin-commons
COPY llm-vaadin-commons-extensions /build/llm-vaadin-commons-extensions
COPY nomd-protocol /build/nomd-protocol
COPY nomd-server/pom.xml /build/nomd-server/pom.xml
RUN find /build -type f ! -name pom.xml -delete \
    && find /build -depth -type d -empty -delete

FROM maven:3.9-eclipse-temurin-25 AS builder

# libatomic: the Node.js that Vaadin downloads for the frontend build needs it (from Node 26 on), the Maven image has none
RUN apt-get update && apt-get install -y --no-install-recommends libatomic1 && rm -rf /var/lib/apt/lists/*

WORKDIR /build

# Cache dependencies: everything the reactor of the parent POM needs (the libraries and Maven plugins of the platform, the
# application and the extensions), its own modules left out. What go-offline can't see (what a Maven plugin loads while it
# runs, Node.js and the npm packages of the frontend) is downloaded by the builds below.
COPY --from=poms /build /build
RUN mvn dependency:go-offline -B -f /build/pom.xml

# The sources, then the platform (with its protocol), nomd's protocol and the application in one run of the reactor.
# install, not just package: the platform's JAR and the parent POMs go into the local Maven repository, where the
# extensions stage below finds them. Then everything the later stages don't need is deleted in the same step, so it
# never gets into the layer: the frontend tooling (node_modules, Node.js in ~/.vaadin, the npm cache), the target
# folders of the platform and of both protocol modules, nomd-server/target except the WAR, and the WAR's copy in the
# local repository. Tens of thousands of files that the classic builder would otherwise write into the layer after the build, a long
# pause before the next step.
COPY llm-vaadin-commons ./llm-vaadin-commons
COPY llm-vaadin-commons-extensions ./llm-vaadin-commons-extensions
COPY nomd-protocol ./nomd-protocol
COPY nomd-server/src ./nomd-server/src
COPY .git ./.git
RUN mvn -B clean install -DskipTests -pl nomd-server -am \
    && rm -rf nomd-server/node_modules "$HOME/.vaadin" "$HOME/.npm" "$HOME/.cache" \
        llm-vaadin-commons/target llm-vaadin-commons/protocol/target nomd-protocol/target \
    && find nomd-server/target -mindepth 1 -maxdepth 1 ! -name '*.war' -exec rm -rf {} + \
    && find "$HOME/.m2/repository/io/github/enerccio/nomd-server" -name '*.war' -delete

# The extensions that come with nomd, from llm-vaadin-commons-extensions: the model providers Anthropic Claude, Google
# Gemini and xAI Grok and the prompt history, built against the platform the builder installed, in one run of the reactor.
# nomd's own extensions, once there are any, are added to the list. Their tests are not compiled (nothing uses a test JAR
# of these). Not in parallel: it saves no time (the extensions weave with AspectJ, which uses much memory) and a thread
# per CPU ran out of heap. Not part of the image: they are loaded from the extensions folder of the data folder
# (./data/extensions), where rebuild.sh copies them. BuildKit skips these stages for the runtime image.
FROM builder AS extensions-build

ARG EXTENSIONS="anthropic google-genai grok prompt-history"
RUN mkdir /jars \
    && mvn package -B -Dmaven.test.skip=true -pl "$(for e in $EXTENSIONS; do printf 'llm-vaadin-commons-extensions/%s,' "$e"; done | sed 's/,$//')" \
    && for e in $EXTENSIONS; do cp llm-vaadin-commons-extensions/$e/target/*.jar /jars/ || exit 1; done

# The extension JARs; the command copies them into the mounted folder /output, replacing the ones from an earlier build
# (a bind mount exists only when a container runs, so they can't be copied out during the build)
FROM alpine:3 AS extensions

COPY --from=extensions-build /jars /jars

CMD ["sh", "-c", "mkdir -p /output && rm -f /output/*.jar && cp /jars/*.jar /output/ && ls -l /output"]

FROM jetty:12-jdk25-eclipse-temurin AS runtime

USER jetty
WORKDIR $JETTY_BASE

RUN java -jar "$JETTY_HOME/start.jar" --create-startd \
    --add-modules=server,http,ee11-deploy,ee11-websocket-jakarta,ee11-webapp,ee11-jsp

COPY --from=builder /build/nomd-server/target/*.war $JETTY_BASE/webapps/ROOT.war

USER root
RUN mkdir -p /var/nomd/.nomd && chown -R jetty:jetty /var/nomd
# no COPY --chmod: it needs BuildKit, which the classic builder of older docker/docker-compose v1 lacks
COPY docker-entrypoint.sh /usr/local/bin/nomd-entrypoint.sh
RUN chmod 755 /usr/local/bin/nomd-entrypoint.sh

# starts as root to fix the owner of the data folder (a bind mount created by Docker is owned by root), then runs
# Jetty as jetty, see docker-entrypoint.sh
EXPOSE 8080

# healthy when the app answers with a page (the login redirect counts); the image has no curl, so bash opens the socket.
# Vaadin takes a while to start, hence the long start period
HEALTHCHECK --interval=30s --timeout=5s --start-period=120s --retries=3 \
    CMD bash -c 'exec 3<>/dev/tcp/127.0.0.1/8080 && printf "GET / HTTP/1.0\r\nHost: localhost\r\n\r\n" >&3 && head -n1 <&3 | grep -Eq "HTTP/1\.. (2|3)[0-9][0-9]"' || exit 1

ENTRYPOINT ["/usr/local/bin/nomd-entrypoint.sh"]
CMD ["java", "-jar", "/usr/local/jetty/start.jar"]