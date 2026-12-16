cd ~/VektorHUD
[ -f release.jks ] && exit 0
PW=$(head -c 18 /dev/urandom | base64 | tr -dc A-Za-z0-9)
echo "password=$PW" > signing.properties
"/c/Users/MONSTER/AppData/Local/Programs/Eclipse Adoptium/jdk-17.0.17.10-hotspot/bin/keytool" -genkeypair -keystore release.jks -alias key -keyalg RSA -keysize 2048 -validity 10000 -storepass "$PW" -keypass "$PW" -dname "CN=VEKTOR" 2>&1 | tail -1
