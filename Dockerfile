FROM qclnexusrp.testbbh.com:4449/ubi9/openjdk-17:latest as build

USER root

RUN groupadd --gid 1000 makrchatusergroup && useradd --uid 1000 --gid 1000 -m makrchatuser

WORKDIR /app

COPY maker-chat-gui.war /app/app.war

RUN chown makrchatuser:makrchatusergroup /app 

ENV SPRING_PROFILES_ACTIVE=rd \
    JAVA_OPTS="-Xms256m -Xmx512m" \
    APP_PORT=8080

EXPOSE ${APP_PORT}

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.war  --server.port=$APP_PORT --spring.profiles.active=$SPRING_PROFILES_ACTIVE"]
