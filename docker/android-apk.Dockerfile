FROM eclipse-temurin:21-jdk AS builder

ARG DEBIAN_FRONTEND=noninteractive
ARG ANDROID_CMDLINE_TOOLS_ZIP=commandlinetools-linux-13114758_latest.zip
ENV ANDROID_SDK_ROOT=/opt/android-sdk
ENV ANDROID_HOME=/opt/android-sdk
ENV PATH="/opt/android-sdk/cmdline-tools/latest/bin:/opt/android-sdk/platform-tools:${PATH}"

RUN apt-get update && apt-get install -y --no-install-recommends wget unzip git ca-certificates \
    && rm -rf /var/lib/apt/lists/*
RUN mkdir -p /opt/android-sdk/cmdline-tools \
    && wget -q "https://dl.google.com/android/repository/${ANDROID_CMDLINE_TOOLS_ZIP}" -O /tmp/tools.zip \
    && unzip -q /tmp/tools.zip -d /opt/android-sdk/cmdline-tools \
    && mv /opt/android-sdk/cmdline-tools/cmdline-tools /opt/android-sdk/cmdline-tools/latest \
    && rm /tmp/tools.zip
RUN yes | sdkmanager --licenses >/dev/null \
    && sdkmanager --channel=3 "platforms;android-37.0" "build-tools;36.0.0" "platform-tools"

WORKDIR /work
RUN git clone --filter=blob:none https://github.com/vsindustries/idscan-sdk.git /work/third_party/idscan-sdk && cd /work/third_party/idscan-sdk && git checkout 17ed8b27f9422b28648ea882bf303e6dad15bc65
RUN --mount=type=cache,target=/root/.gradle cd /work/third_party/idscan-sdk && chmod +x gradlew && ./gradlew --no-daemon --no-configuration-cache downloadModels
RUN --mount=type=cache,target=/root/.gradle cd /work/third_party/idscan-sdk && ./gradlew --no-daemon --no-configuration-cache :idscan-core:publishToMavenLocal :idscan-core-android:publishToMavenLocal :idscan-ui-bundled:publishToMavenLocal
RUN mkdir -p /work/third_party/idscan-sdk/build/passauth-maven && cp -a /root/.m2/repository/com /work/third_party/idscan-sdk/build/passauth-maven/
# Pin the upstream SDK. Its native binaries are distributed by Doubango.
ARG ULTIMATE_MRZ_COMMIT=db64de7a955de75c2b554f44923d0eedffe9cd56
RUN git clone --filter=blob:none https://github.com/DoubangoTelecom/ultimateMRZ-SDK.git /work/third_party/ultimateMRZ-SDK \
    && cd /work/third_party/ultimateMRZ-SDK \
    && git checkout --detach "${ULTIMATE_MRZ_COMMIT}"
# Passauf is tracked as a Git-sourced dependency. SHA-1 upstream cannot be a
# native submodule of this SHA-256 PassAuth repository.
ARG PASSAUF_COMMIT=d738a328e0cf012567c6d6d9e8275d6d94380409
RUN git clone --branch android https://github.com/aveao/passauf.git /work/third_party/passauf \
    && cd /work/third_party/passauf \
    && git checkout --detach "${PASSAUF_COMMIT}"
COPY android/ /work/android/
RUN cp /work/third_party/passauf/android/app/src/main/assets/tessdata/ocrb.traineddata /work/android/app/src/main/assets/tessdata/ocrb.traineddata
RUN --mount=type=cache,target=/root/.gradle sed -i 's/\r$//' /work/android/gradlew \
    && chmod +x /work/android/gradlew \
    && cd /work/android \
    && ./gradlew --no-daemon :app:assembleDebug
RUN mkdir -p /out && cp /work/android/app/build/outputs/apk/debug/app-debug.apk /out/passauth-debug.apk

FROM scratch AS export
COPY --from=builder /out/ /out/
