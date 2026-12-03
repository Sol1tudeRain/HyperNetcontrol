#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
test -d "$SDK"
PLATFORM=$(find "$SDK/platforms" -name android.jar | sort -V | tail -1)
TOOLS=$(find "$SDK/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)
test -f "$PLATFORM"; test -x "$TOOLS/d8"
mkdir -p build/stubsrc/de/robv/android/xposed/callbacks build/stubs build/classes build/dex
cat > build/stubsrc/de/robv/android/xposed/IXposedHookLoadPackage.java <<'EOF'
package de.robv.android.xposed;
public interface IXposedHookLoadPackage {void handleLoadPackage(de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam p)throws Throwable;}
EOF
cat > build/stubsrc/de/robv/android/xposed/callbacks/XC_LoadPackage.java <<'EOF'
package de.robv.android.xposed.callbacks;
public class XC_LoadPackage {public static class LoadPackageParam {public String packageName;public ClassLoader classLoader;}}
EOF
cat > build/stubsrc/de/robv/android/xposed/XC_MethodHook.java <<'EOF'
package de.robv.android.xposed;
public class XC_MethodHook {
 public class Unhook {}
 public static class MethodHookParam {public Object thisObject;public Object[] args;public boolean hasThrowable(){return false;} public void setResult(Object result){}}
 protected void beforeHookedMethod(MethodHookParam p)throws Throwable{}
 protected void afterHookedMethod(MethodHookParam p)throws Throwable{}
}
EOF
cat > build/stubsrc/de/robv/android/xposed/XposedBridge.java <<'EOF'
package de.robv.android.xposed;
public class XposedBridge {
 public static void log(String s){} public static void log(Throwable t){}
 public static java.util.Set<XC_MethodHook.Unhook> hookAllMethods(Class<?> c,String m,XC_MethodHook h){return null;}
}
EOF
cat > build/stubsrc/de/robv/android/xposed/XposedHelpers.java <<'EOF'
package de.robv.android.xposed;
public class XposedHelpers {
 public static XC_MethodHook.Unhook findAndHookMethod(Class<?> c,String m,Object... a){return null;}
 public static Object callMethod(Object o,String m,Object... a){return null;}
 public static Object callStaticMethod(Class<?> c,String m,Object... a){return null;}
 public static Object getObjectField(Object o,String f){return null;}
}
EOF
javac -source 8 -target 8 -d build/stubs $(find build/stubsrc -name '*.java')
jar cf build/xposed-compile-only.jar -C build/stubs .
javac -encoding UTF-8 -source 8 -target 8 -cp "$PLATFORM:build/xposed-compile-only.jar" -d build/classes $(find src -name '*.java')
jar cf build/module.jar -C build/classes .
"$TOOLS/d8" --lib "$PLATFORM" --classpath build/xposed-compile-only.jar --min-api 29 --output build/dex build/module.jar
"$TOOLS/aapt" package -f -M AndroidManifest.xml -I "$PLATFORM" -A assets -F build/unsigned.apk
(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$TOOLS/zipalign" -f 4 build/unsigned.apk build/aligned.apk
# Signing key must be supplied privately; never create a new key each build.
if [[ -n "${HNC_KEYSTORE:-}" && -n "${HNC_SIGNING_PASSWORD:-}" ]]; then
 "$TOOLS/apksigner" sign --ks "$HNC_KEYSTORE" --ks-pass env:HNC_SIGNING_PASSWORD --key-pass env:HNC_SIGNING_PASSWORD --ks-key-alias hypernetcontrol --out build/HyperNetcontrol-test.apk build/aligned.apk
 "$TOOLS/apksigner" verify --verbose --print-certs build/HyperNetcontrol-test.apk
fi
cp "$TOOLS/lib/apksigner.jar" build/apksigner.jar
