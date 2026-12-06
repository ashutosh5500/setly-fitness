# Setly

Native Android workout logger for gym-goers (Kotlin, Jetpack Compose, Room, Hilt).
Modules: `:app` (UI), `:core:domain` (pure Kotlin logic), `:core:data` (Room, backup, Drive sync).

## UI work
**Before touching any screen, dialog, menu, icon, string or theme value, invoke the `setly-ui` skill**
(`.claude/skills/setly-ui/SKILL.md`) and follow it. The UI must be simple and explain itself.
UI changes are presentation-only: do not change behaviour, data or backup formats unless asked.

## Build / run
```
export JAVA_HOME=~/dev/jdk ANDROID_HOME=~/dev/android-sdk JAVA_TOOL_OPTIONS=-Djava.net.preferIPv4Stack=true
./gradlew :app:assembleDebug
~/dev/android-sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk
```
