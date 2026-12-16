cd ~/VektorHUD
[ -f release.jks ] && exit 0
PW=$(head -c 18 /dev/urandom | base64 | tr -dc A-Za-z0-9)
echo "password=$PW" > signing.properties
"$JAVA_HOME/bin/keytool" -genkeypair -keystore release.jks -alias key -keyalg RSA -keysize 2048 -validity 10000 -storepass "$PW" -keypass "$PW" -dname "CN=VEKTOR" 2>&1 | tail -1
