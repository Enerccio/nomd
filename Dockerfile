# Stages: builder (the platform from the submodule llm-vaadin-commons and the WAR), extensions-build and extensions (the
# extensions that come with nomd, as JARs; see docker-compose.extensions.yml) and runtime (the image, the default
# target, so it must stay the last stage).
FROM maven:3.9-eclipse-temurin-25 AS builder

WORKDIR /build

# the parent POM aggregates the platform (submodule llm-vaadin-commons), the protocol, the application and the extensions
# (submodule llm-vaadin-commons-extensions): Maven reads every module's POM, so all three come in; only the application and the
# platform it needs are built. The submodules must be checked out (git submodule update --init).
# install, not just package: the platform's JAR and the parent POMs go into the local Maven repository, where the
# extensions stage below finds them. Then everything the later stages don't need is deleted in the same step, so it
# never gets into the layer: the frontend tooling (node_modules, Node.js in ~/.vaadin, the npm cache), the target
# folders of the platform and of both protocol modules, nomd-server/target except the WAR, and the WAR's copy in the
# local repository. Tens of thousands of files that the classic builder would otherwise write into the layer after the build, a long
# pause before the next step.
COPY pom.xml .
COPY llm-vaadin-commons ./llm-vaadin-commons
COPY llm-vaadin-commons-extensions ./llm-vaadin-commons-extensions
COPY nomd-protocol ./nomd-protocol
COPY nomd-server/pom.xml ./nomd-server/pom.xml
COPY nomd-server/src ./nomd-server/src
COPY .git ./.git
RUN mvn -B clean install -DskipTests -pl nomd-server -am \
    && rm -rf nomd-server/node_modules "$HOME/.vaadin" "$HOME/.npm" "$HOME/.cache" \
        llm-vaadin-commons/target llm-vaadin-commons/protocol/target nomd-protocol/target \
    && find nomd-server/target -mindepth 1 -maxdepth 1 ! -name '*.war' -exec rm -rf {} + \
    && find "$HOME/.m2/repository/io/github/enerccio/nomd-server" -name '*.war' -delete

# The extensions that come with nomd, from llm-vaadin-commons-extensions: the model providers Anthropic Claude, Google
# Gemini and xAI Grok and the prompt history, built against the platform the builder installed. nomd's own
# extensions, once there are any, are added to the list. Not part of the image: they are loaded from the extensions
# folder of the data folder (./data/extensions), where rebuild.sh copies them. BuildKit skips these stages for the
# runtime image.
FROM builder AS extensions-build

ARG EXTENSIONS="anthropic google-genai grok prompt-history"
RUN mkdir /jars \
    && mvn package -B -DskipTests -pl "$(for e in $EXTENSIONS; do printf 'llm-vaadin-commons-extensions/%s,' "$e"; done | sed 's/,$//')" \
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