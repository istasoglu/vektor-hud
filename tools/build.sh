cd ~/VektorHUD
export JAVA_HOME="${JAVA_HOME:?set JAVA_HOME to a JDK 17}"
~/.gradle/wrapper/dists/gradle-9.7.1-bin/*/gradle-9.7.1/bin/gradle.bat --console=plain "$@" 2>&1 | grep -v '^> Task' | tail -30
