# The Android SDK and the devices of the app tasks and of dev:setup. Sourced, never run.
# shellcheck shell=bash
# shellcheck disable=SC2034 # the constants are read by the tasks that source this file.

HOST_SYSTEM=$(uname -s)
readonly HOST_SYSTEM
HOST_MACHINE=$(uname -m)
readonly HOST_MACHINE

# Where the SDK lies: ANDROID_HOME when set, else where Android Studio and dev:setup put it.
if [[ $HOST_SYSTEM == Darwin ]]; then
  export ANDROID_HOME=${ANDROID_HOME:-$HOME/Library/Android/sdk}
else
  export ANDROID_HOME=${ANDROID_HOME:-$HOME/Android/Sdk}
fi

readonly ANDROID_HOME

# The emulator image for the processor of this machine.
case $HOST_MACHINE in
  arm64 | aarch64) readonly SYSTEM_IMAGE='system-images;android-36.1;google_apis;arm64-v8a' ;;
  *) readonly SYSTEM_IMAGE='system-images;android-36.1;google_apis;x86_64' ;;
esac

readonly ADB=$ANDROID_HOME/platform-tools/adb
readonly AVD=${AVD:-NovelRealm}
readonly APP_ID=com.novelrealm.mobile

# What the checks of the app add to the command line of Gradle. They fill the 2 GB that gradle.properties allows, a
# limit that spares the machine of a developer. A CI runner has the memory: Gradle takes 4 GB there, and the Kotlin
# compiler, which follows Gradle unless told, keeps its 2 GB.
if [[ -n ${CI:-} ]]; then
  readonly GRADLE_MEMORY=('-Dorg.gradle.jvmargs=-Xmx4g -Dfile.encoding=UTF-8' -Pkotlin.daemon.jvmargs=-Xmx2g)
else
  readonly GRADLE_MEMORY=()
fi

# In step with compileSdk in apps/mobile/app/build.gradle.kts.
readonly SDK_PACKAGES=('platform-tools' 'platforms;android-37.1' 'build-tools;36.0.0')

booted() {
  local state

  state=$("$ADB" shell getprop sys.boot_completed 2> /dev/null) || return 1
  [[ ${state%$'\r'} == 1 ]]
}

# The `android` command of the cmdline-tools, without the usage data it would send to Google.
android_cli() {
  "$ANDROID_HOME/cmdline-tools/latest/bin/android" --no-metrics --sdk="$ANDROID_HOME" "$@"
}

# Prints the SHA-1 and the file name of the cmdline-tools Google lists as latest for this system.
cmdline_tools_entry() {
  local system listing

  case "$HOST_SYSTEM" in
    Linux) system=linux ;;
    Darwin) system=mac ;;
    *) fail "No Android cmdline-tools for $HOST_SYSTEM." ;;
  esac

  listing=$(curl -fsSL https://dl.google.com/android/repository/repository2-3.xml) \
    || fail "Could not download the list of Android packages from Google."
  node "${BASH_SOURCE[0]%/*}/cmdline-tools.mjs" "$system" <<< "$listing" \
    || fail "Could not find the cmdline-tools for $system in Google's repository."
}

sha1_of() {
  local file=$1
  local line

  if command -v sha1sum > /dev/null; then
    line=$(sha1sum "$file")
  else
    line=$(shasum -a 1 "$file")
  fi

  echo "${line%% *}"
}

# Downloads the cmdline-tools Google lists as latest for this system, checked against the SHA-1 Google lists with it.
install_cmdline_tools() {
  local work entry checksum file actual

  # cmdline_tools_entry has said why when it fails.
  entry=$(cmdline_tools_entry) || exit 1
  checksum=${entry%% *}
  file=${entry#* }

  work=$(mktemp -d)
  curl -fsSL -o "$work/tools.zip" "https://dl.google.com/android/repository/$file" \
    || fail "Could not download the cmdline-tools from Google."
  actual=$(sha1_of "$work/tools.zip")
  [[ $actual == "$checksum" ]] || fail "The cmdline-tools download does not match its checksum."

  unzip -q "$work/tools.zip" -d "$work"
  mkdir -p "$ANDROID_HOME/cmdline-tools"
  rm -rf "$ANDROID_HOME/cmdline-tools/latest"
  mv "$work/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
  rm -rf "$work"
}

install_sdk_packages() {
  local package

  [[ -x "$ANDROID_HOME/cmdline-tools/latest/bin/android" ]] || install_cmdline_tools

  for package in "$@"; do
    android_cli sdk install "$package"
  done
}

create_avd() {
  local config="$HOME/.android/avd/$AVD.avd/config.ini"

  local avdmanager="$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager"

  echo no | "$avdmanager" create avd -n "$AVD" -k "$SYSTEM_IMAGE" -d pixel_8 > /dev/null

  # A hardware keyboard, the GPU of the host and room for the app and Google services.
  sed -i.bak \
    -e 's/^hw.keyboard=.*/hw.keyboard=yes/' \
    -e 's/^hw.gpu.enabled=.*/hw.gpu.enabled=yes/' \
    -e 's/^hw.ramSize=.*/hw.ramSize=4G/' \
    "$config"
  rm -f "$config.bak"
}

avd_exists() {
  [[ -f "$HOME/.android/avd/$AVD.ini" ]]
}

# Prints the packages of SDK_PACKAGES the SDK lacks, one per line.
missing_sdk_packages() {
  local package

  for package in "${SDK_PACKAGES[@]}"; do
    if [[ ! -d "$ANDROID_HOME/${package//;//}" ]]; then
      echo "$package"
    fi
  done
}
