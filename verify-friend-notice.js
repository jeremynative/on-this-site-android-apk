// Friends while the app is closed (FriendNotice.java; Jeremy, 2026-12-28): one question an hour, with a key that opens nothing
// else; nothing while the app is in front, nothing twice, and nothing at all once the person logged out or switched it off.
const assert = require("node:assert/strict"), fs = require("node:fs");
const java = name => fs.readFileSync(`app/src/main/java/com/nativelongisland/onthissite/${name}.java`, "utf8").replace(/\r\n/g, "\n");
const notice = java("FriendNotice"), manifest = fs.readFileSync("app/src/main/AndroidManifest.xml", "utf8").replace(/\r\n/g, "\n"), main = java("MainActivity");
const part = head => { const at = notice.indexOf(head); assert(at > 0, `${head} is there`); return notice.slice(at, notice.indexOf("\n    }\n", at)); };
assert.match(manifest, /<service\s+android:name="\.FriendNotice"\s+android:exported="false"\s+android:permission="android\.permission\.BIND_JOB_SERVICE" \/>/);
assert.match(java("AppBridge"), /@JavascriptInterface\s+public String friendNotices\(String token, String key, String known, boolean ask\) \{\s+if \(!activity\.validBridgeToken\(token\)\) return "";/);
assert.match(part("static synchronized void set("), /if \(wanted\.isEmpty\(\)\) \{\s+forget\(app\);\s+return;/, "no key: it ends");
const forget = part("private static void forget("); assert(/jobs\.cancel\(JOB_ID\)/.test(forget) && /edit\(\)\.clear\(\)/.test(forget), "and nothing of it stays");
const look = part("static void look("), tell = part("private static synchronized void tell(");
assert.match(look, /key\.isEmpty\(\) \|\| MainActivity\.inFront\) return;/); assert.match(look, /code == 403\) \{[^}]*forget\(app\);/, "a key that is no longer good ends it");
assert.match(tell, /!key\.equals\(kept\.getString\(PREF_KEY, ""\)\) \|\| MainActivity\.inFront\) return;/, "not for somebody who logged out meanwhile");
assert.match(tell, /if \(known\.contains\(one\.getKey\(\)\)\) continue;/, "nothing twice");
assert.match(notice, /setPeriodic\(60 \* 60_000L\)/); assert.match(notice, /static void qaTell\(Context context, String news\) \{\s+if \(!BuildConfig\.DEBUG\) return;/);
assert(/protected void onResume\(\) \{\s+super\.onResume\(\);\s+inFront = true;/.test(main) && /protected void onPause\(\) \{\s+inFront = false;/.test(main));
assert(!/latitude|longitude|LocationManager|getLastKnownLocation/i.test(notice), "nothing about where anybody is");
console.log("Friend notices: asked for once an hour while the app is closed, told once, and ended with the login.");
