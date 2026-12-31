#!/bin/sh
# Source this before any Gradle command in this sandbox:
#   . scripts/setup-env.sh
#
# Why each piece exists:
#  - LD_PRELOAD shim: the sandbox runs inside proot, which refuses
#    mprotect(PROT_EXEC) on anonymous pages, so the JVM aborts with
#    "Failed to mark memory page as executable". The shim re-maps the page
#    with MAP_FIXED and restores its contents.
#  - aapt2 override: Google ships only x86-64 Linux aapt2, so it runs under
#    qemu-x86_64 with a Debian glibc sysroot.
#  - JAVA_HOME 11: Gradle 6.7.1 / AGP 3.5.4 cannot run on JDK 17+
#    (Groovy fails with "Unsupported class file major version 61", and the
#    javac plugin hits an IllegalAccessError on jdk.compiler internals).
#    Switch to /usr/lib/jvm/java-17-openjdk only after the Stage C1 upgrade.
#  - GRADLE_USER_HOME: keep one shared cache regardless of which shell runs.

export JAVA_HOME=/usr/lib/jvm/java-11-openjdk
export PATH="$JAVA_HOME/bin:$PATH"
export ANDROID_HOME=/opt/android-sdk
export ANDROID_SDK_ROOT=/opt/android-sdk
export LD_PRELOAD=/workspace/.probe/shim.so
export AAPT2_OVERRIDE=/workspace/.probe/aapt2bin/aapt2
export GRADLE_OPTS="-Dorg.gradle.jvmargs=-Xmx2g -Dfile.encoding=UTF-8"
