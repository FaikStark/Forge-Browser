#!/usr/bin/env bash
# Emulatorde acilis testi: eklenti, bolunmus alanlar ve menu ekranlari cokmeden calismali.
set -euo pipefail
P=com.starkforge.browser
adb install -r "$APK"
cat > /tmp/forge.xml <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
  <string name="exts">[{"name":"CI","match":"example.com","js":"document.body.innerHTML='&lt;h1&gt;EKLENTI-CALISTI&lt;/h1&gt;'","css":"h1{color:red}","on":true}]</string>
</map>
XML
adb push /tmp/forge.xml /data/local/tmp/forge.xml
adb shell "run-as $P sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/forge.xml shared_prefs/forge.xml'"
python3 e2e/ui.py
