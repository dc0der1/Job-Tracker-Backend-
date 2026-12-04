# The API as a GraalVM native executable: starts in well under a second, which
# matters on Cloud Run, where an instance starts when a request arrives after
# the service has scaled to zero.
#
#   docker build -t trackr-api .
#   docker run -p 8080:8080 --env-file .env trackr-api
#
# The build needs ~8 GB of memory and takes several minutes.

# ---- Build ----
FROM ghcr.io/graalvm/native-image-community:25 AS build
# Gradle's wrapper script needs xargs.
RUN microdnf install -y findutils && microdnf clean all
WORKDIR /app

# Gradle and the dependencies first, so they're cached while only the code changes.
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
RUN ./gradlew --no-daemon --quiet dependencies > /dev/null

COPY src src
RUN ./gradlew --no-daemon nativeCompile

# ---- Run ----
# Just glibc and CA certificates (for Neon, R2 and Google), running as a non-root user.
FROM gcr.io/distroless/base-debian12:nonroot
# The executable also needs zlib, which this image doesn't include.
COPY --from=build /usr/lib64/libz.so.1 /lib/x86_64-linux-gnu/libz.so.1
COPY --from=build /app/build/native/nativeCompile/jobTracker /app/jobTracker
EXPOSE 8080
ENTRYPOINT ["/app/jobTracker"]
