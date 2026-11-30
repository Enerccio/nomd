@echo off
rem Starts nomd on the bundled Java runtime. Options: nomd --help
rem Extra JVM options can be passed in NOMD_JAVA_OPTS (e.g. -Xmx2g).
setlocal
set "DIR=%~dp0.."
"%DIR%\runtime\bin\java.exe" -Djdk.attach.allowAttachSelf=true -XX:+EnableDynamicAgentLoading --enable-native-access=ALL-UNNAMED %NOMD_JAVA_OPTS% -jar "%DIR%\app\nomd-launcher.jar" %*
