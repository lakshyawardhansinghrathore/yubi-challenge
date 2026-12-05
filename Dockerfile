FROM eclipse-temurin:21-jdk-alpine@sha256:c07bb82e004a166b5d3d63b84ad70e2e822f228505e2e0c0b8dfdc2890d22f13 AS build
WORKDIR /build
COPY distribution/runtime-libs.* /build/distribution/
RUN cd distribution && sha256sum -c runtime-libs.sha256 \
    && mkdir /build/lib && cd /build/lib && jar xf /build/distribution/runtime-libs.zip
COPY src/main src/main
RUN mkdir classes && find src/main/java -name '*.java' | sort > sources.txt \
    && javac --release 21 -encoding UTF-8 -parameters -cp 'lib/*' -d classes @sources.txt \
    && cp -R src/main/resources/. classes/ && jar --create --file app.jar -C classes .

FROM eclipse-temurin:21-jre@sha256:6685f53f44eb3e4878625c6995e05384066e9d400df2eb18fcc7888740492ec7
WORKDIR /app
RUN mkdir runtime && chown 10001:10001 runtime
COPY --from=build /build/app.jar app.jar
COPY --from=build /build/lib lib
COPY benchmarks benchmarks
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java","-cp","app.jar:lib/*","dev.voiceguard.VoiceGuard"]
CMD ["--spring.main.web-application-type=none","--spring.datasource.url=jdbc:h2:mem:evaluation","--voiceguard.evaluate=true"]

