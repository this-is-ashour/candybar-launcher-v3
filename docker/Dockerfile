# Android build environment for Candybar Launcher (KitKat / API 19 target). Build tools are x86_64-only, so run as amd64.
FROM --platform=linux/amd64 eclipse-temurin:17-jdk-jammy
RUN apt-get update && apt-get install -y --no-install-recommends unzip wget ca-certificates librsvg2-bin && rm -rf /var/lib/apt/lists/*
ENV ANDROID_HOME=/opt/android-sdk
RUN mkdir -p $ANDROID_HOME/cmdline-tools && cd /tmp \
 && wget -q https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip -O t.zip \
 && unzip -q t.zip && mv cmdline-tools $ANDROID_HOME/cmdline-tools/latest && rm t.zip
ENV PATH=$PATH:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/build-tools/34.0.0
RUN yes | sdkmanager --licenses >/dev/null && sdkmanager "platforms;android-34" "build-tools;34.0.0" "platform-tools" >/dev/null
RUN cd /tmp && wget -q https://services.gradle.org/distributions/gradle-8.5-bin.zip && unzip -q gradle-8.5-bin.zip -d /opt && rm gradle-8.5-bin.zip
ENV PATH=$PATH:/opt/gradle-8.5/bin GRADLE_USER_HOME=/cache/gradle
WORKDIR /src
