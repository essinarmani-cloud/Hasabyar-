name: build-apk
on: [push, workflow_dispatch]
jobs:
  apk:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - name: make project
        run: |
          mkdir -p p/app/src/main/java/ir/hesabyar
          cp *.java p/app/src/main/java/ir/hesabyar/
          cd p
          cat > settings.gradle <<'EOF'
          pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
          dependencyResolutionManagement { repositories { google(); mavenCentral() } }
          include ':app'
          EOF
          cat > app/build.gradle <<'EOF'
          plugins { id 'com.android.application' version '8.5.2' }
          android {
            namespace 'ir.hesabyar'
            compileSdk 34
            defaultConfig { applicationId 'ir.hesabyar'; minSdk 26; targetSdk 33; versionCode 1; versionName '0.1' }
            compileOptions { sourceCompatibility JavaVersion.VERSION_17; targetCompatibility JavaVersion.VERSION_17 }
          }
          tasks.withType(JavaCompile).configureEach { options.encoding = 'UTF-8' }
          EOF
          cat > app/src/main/AndroidManifest.xml <<'EOF'
          <manifest xmlns:android="http://schemas.android.com/apk/res/android">
            <uses-permission android:name="android.permission.RECEIVE_SMS" />
            <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
            <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
            <application android:label="حساب‌یار" android:supportsRtl="true" android:allowBackup="false"
                android:theme="@android:style/Theme.DeviceDefault.DayNight">
              <activity android:name=".MainActivity" android:exported="true">
                <intent-filter>
                  <action android:name="android.intent.action.MAIN" />
                  <category android:name="android.intent.category.LAUNCHER" />
                </intent-filter>
              </activity>
              <receiver android:name=".SmsReceiver" android:exported="true"
                  android:permission="android.permission.BROADCAST_SMS">
                <intent-filter><action android:name="android.provider.Telephony.SMS_RECEIVED" /></intent-filter>
              </receiver>
              <service android:name=".DailyJob" android:exported="false"
                  android:permission="android.permission.BIND_JOB_SERVICE" />
            </application>
          </manifest>
          EOF
                - run: sh icon.sh
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '8.7'
      - run: gradle assembleDebug
        working-directory: p
      - uses: actions/upload-artifact@v4
        with:
          name: hesabyar-apk
          path: p/app/build/outputs/apk/debug/app-debug.apk
