# Make A Tester APK

ADR 0002 R-FDROID-4 owns the rules for the developer key. The operator does these steps on the host.
An agent does not do them, because an agent does not read the key or the password.

## Make The Key One Time

1. Make a private folder for the key:

   ```bash
   mkdir -m 700 /home/citizen/.rainbrook-signing
   ```

2. Make the key. `keytool` asks two times for a new password. Use a long password from your password manager.

   ```bash
   keytool -genkeypair -storetype PKCS12 -keystore /home/citizen/.rainbrook-signing/rainbrook-release.p12 -alias rainbrook -keyalg RSA -keysize 4096 -validity 10950 -dname "CN=Rainbrook"
   ```

3. Let only your account read the file:

   ```bash
   chmod 600 /home/citizen/.rainbrook-signing/rainbrook-release.p12
   ```

4. Keep a copy of `rainbrook-release.p12` on a different device. Keep the password in the password manager.

If you lose the key or the password, no update installs on the phones of the testers. Do not make the key again.
There is no properties file, because `apksigner` asks for the password.

## Make The APK

1. Run this command. At the end, `apksigner` asks for the password of the key.

   ```bash
   /home/citizen/build/rainbrook-android/scripts/build-tester-apk.sh
   ```

2. The last line of the output gives the path of the APK. The folder is
   `/home/citizen/build/rainbrook-android/build/tester/`, and the file name has the version and the commit.
3. If the script shows a warning about `origin/main`, push the commit before you publish the APK.
4. Publish the APK with the steps in `docs/runbooks/rainbrook-org.md` of `~/build/musicindex`.

## Install The APK On A Phone

The phone needs Android 8.0 or a subsequent version, and a 64-bit ARM processor.

1. If a debug version of Rainbrook is on the phone, remove it. The removal deletes its Library and its settings.
2. Open the APK file on the phone.
3. If Android asks, permit the installation of apps from that source.
