FROM maven:3.9-eclipse-temurin-25 AS builder

WORKDIR /build

# the parent POM aggregates the platform (submodule llm-vaadin-commons), the protocol, the application and the extensions
# (submodule llm-vaadin-commons-extensions): Maven reads every module's POM, so all three come in; only the application and the
# platform it needs are built. The submodules must be checked out (git submodule update --init)
COPY pom.xml .
COPY llm-vaadin-commons ./llm-vaadin-commons
COPY llm-vaadin-commons-extensions ./llm-vaadin-commons-extensions
COPY nomd-protocol ./nomd-protocol
COPY nomd-server/pom.xml ./nomd-server/pom.xml
COPY nomd-server/src ./nomd-server/src
COPY .git ./.git
RUN mvn -B clean package -DskipTests -pl nomd-server -am

FROM jetty:12-jdk25-eclipse-temurin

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