set -e
R=p/app/src/main/res
mkdir -p $R/mipmap-anydpi-v26 $R/drawable
cat > $R/mipmap-anydpi-v26/ic_launcher.xml <<'X'
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
  <background android:drawable="@drawable/ic_bg" />
  <foreground android:drawable="@drawable/ic_fg" />
</adaptive-icon>
X
cat > $R/drawable/ic_bg.xml <<'X'
<shape xmlns:android="http://schemas.android.com/apk/res/android">
  <gradient android:angle="315" android:startColor="#139C90" android:endColor="#0B3C5D" />
</shape>
X
cat > $R/drawable/ic_fg.xml <<'X'
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
  <path android:fillColor="#FFFFFF" android:pathData="M30,66h11v12h-11z M48,52h11v26h-11z M66,38h11v40h-11z" />
  <path android:fillColor="#FFC94D" android:pathData="M28,52 L48,35 L57,41 L70,29 L64,28 L65,23 L80,25 L79,40 L74,39 L74,33 L58,48 L49,42 L32,57 Z" />
</vector>
X
sed -i 's|<application |<application android:icon="@mipmap/ic_launcher" |' p/app/src/main/AndroidManifest.xml
grep -q ic_launcher p/app/src/main/AndroidManifest.xml
