#!/usr/bin/env node
// The base map's "is it still the same file?" questions (BaseMapRenewals, 2026-12-13): one goes to the server a
// minute and answers for every range the map holds, and no range is trusted longer than the server's own answer
// lives. Checked here:
//   1. the map is given the client before it is made, with MapLibre's own limit of requests to a host;
//   2. a question is answered in the app only for the base map's file, only when it names the ETag kept for that
//      address, and only with the life the server's answer has left;
//   3. what is kept comes only from the server's own 200, 206 or 304 and its Cache-Control;
//   4. a slow server is not waited for;
//   5. answerableSeconds and lifeMs give the right numbers (run with javac: the release runner has it).
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { execFileSync, spawnSync } = require("node:child_process");

const root = __dirname;
const read = file => fs.readFileSync(path.join(root, file), "utf8").replace(/\r\n/g, "\n");
const source = read("app/src/main/java/com/nativelongisland/onthissite/BaseMapRenewals.java");
const controller = read("app/src/main/java/com/nativelongisland/onthissite/NativeMapController.java");
const gradle = read("app/build.gradle");
const workflow = read(".github/workflows/build-release-apk.yml");
const assert = (condition, message) => { if (!condition) { console.error(`Base map renewals: ${message}`); process.exit(1); } };

// 1. Installed before the map exists, on MapLibre's own HTTP library and limit.
assert(/MapLibre\.getInstance\(activity\.getApplicationContext\(\)\);\s*BaseMapRenewals\.install\(\);\s*MapLibreMapOptions options/.test(controller), "the client must be given right after MapLibre starts and before the map's options are made");
assert(/dispatcher\.setMaxRequestsPerHost\(MAX_REQUESTS_PER_HOST\);\s*HttpRequestUtil\.setOkHttpClient\(new OkHttpClient\.Builder\(\)\.dispatcher\(dispatcher\)\.addInterceptor\(renewals\)\.build\(\)\);/.test(source) && /MAX_REQUESTS_PER_HOST = 20;/.test(source), "the map's client keeps MapLibre's 20 requests to a host and has this one interceptor");
assert(/implementation "org\.maplibre\.gl:android-sdk-opengl:13\.5\.0"/.test(gradle) && /implementation "com\.squareup\.okhttp3:okhttp:4\.12\.0"/.test(gradle), "okhttp is named at the version MapLibre 13.5.0 brings (4.12.0); change both together");

// 2. What is answered in the app.
assert(/if \(!isBaseMapPath\(request\.url\(\)\.encodedPath\(\)\)\) return chain\.proceed\(request\);/.test(source), "every address but the base map's file goes straight to the server");
assert(/if \(asked == null \|\| asked\.isEmpty\(\) \|\| !namesKnownFile\(address, asked\)\) return fromServer\(chain, request\);/.test(source), "a first request for a range, and a question naming another ETag or address, go to the server");
assert(/return file\.isEmpty\(\) \|\| \(file\.equals\(address\) && etag\.equals\(asked\)\);/.test(source), "a question waits for another's answer only when it is about the kept address and ETag");
assert(/seconds = file\.equals\(address\)\s*\? answerableSeconds\(asked, etag, confirmedAtMs, livesMs, SystemClock\.elapsedRealtime\(\)\)\s*: 0L;/.test(source), "an answer in the app is for the kept address only, by the clock that does not jump");
assert(/\.code\(304\)[\s\S]{0,120}\.header\("ETag", served\)\s*\.header\("Cache-Control", "public, max-age=" \+ seconds\)/.test(source), "the app's answer is a 304 with the kept ETag and only the life the server's answer has left");

// 3. What is kept.
assert(/Response response = chain\.proceed\(request\);[\s\S]{0,400}if \(\(code == 200 \|\| code == 206 \|\| code == 304\) && served != null && !served\.isEmpty\(\)\) \{\s*file = request\.url\(\)\.toString\(\);\s*etag = served;\s*confirmedAtMs = SystemClock\.elapsedRealtime\(\);\s*livesMs = lifeMs\(response\.header\("Cache-Control"\)\);/.test(source), "the kept ETag, its time and its life are set only from the server's own 200, 206 or 304");
assert((source.match(/etag = /g) || []).length === 2 && (source.match(/livesMs = /g) || []).length === 1 && (source.match(/confirmedAtMs = /g) || []).length === 1, "nothing else may set what is kept");

// 4. A slow or failing server is not waited for, and the lock is always given back.
assert(/WAIT_FOR_ANSWER_MS = 3000L;/.test(source) && /mine = asking\.tryLock\(WAIT_FOR_ANSWER_MS, TimeUnit\.MILLISECONDS\);/.test(source) && /if \(!mine\) return fromServer\(chain, request\);/.test(source), "a question waits three seconds at most for another's answer, then goes to the server itself");
assert(/try \{\s*here = answerHere\(request, address, asked\);\s*return here != null \? here : fromServer\(chain, request\);\s*\} finally \{\s*asking\.unlock\(\);\s*\}/.test(source), "the one question is asked with the lock held and the lock is given back whatever happens");
assert(!/Log\.[a-z]\(/.test(source.replace(/if \(BuildConfig\.DEBUG && [^\n]*\{\s*loggedAtMs = confirmedAtMs;\s*Log\.i\([^\n]*\n\s*\}/, "")), "the only log line is the debug build's count, once a minute");
assert(/node verify-base-map-renewals\.js/.test(workflow), "the release must run this check");

// 5. The two rules, run.
const method = name => {
  const start = source.indexOf(`    static long ${name}(`);
  assert(start > 0, `${name} is missing`);
  return source.slice(start, source.indexOf("\n    }\n", start) + 7);
};
const javac = [process.env.JAVA_HOME && path.join(process.env.JAVA_HOME, "bin", "javac"), "javac"].filter(Boolean)
  .find(command => spawnSync(command, ["-version"], { stdio: "ignore" }).status === 0);
if (!javac) {
  assert(!process.env.CI, "the release runner must have javac so that the rules are run");
  console.log("Base map renewals: the shape holds. No javac here, so answerableSeconds and lifeMs were not run (the release runner runs them).");
} else {
  const folder = fs.mkdtempSync(path.join(os.tmpdir(), "base-map-renewals-"));
  fs.writeFileSync(path.join(folder, "Rules.java"), `public class Rules {
${method("answerableSeconds")}
${method("lifeMs")}
    public static void main(String[] args) {
        String e = "\\"abc\\"";
        long[] got = {
            answerableSeconds(e, e, 1000L, 60000L, 1000L),      // just confirmed: the whole minute
            answerableSeconds(e, e, 1000L, 60000L, 31000L),     // half used
            answerableSeconds(e, e, 1000L, 60000L, 59999L),     // 1.001 s left: one second
            answerableSeconds(e, e, 1000L, 60000L, 60001L),     // under a second left: the server
            answerableSeconds(e, e, 1000L, 60000L, 61000L),     // used up
            answerableSeconds(e, e, 1000L, 60000L, 500000L),    // long used up
            answerableSeconds(e, "\\"other\\"", 1000L, 60000L, 2000L), // another file version
            answerableSeconds(e, "", 0L, 0L, 2000L),            // nothing kept yet
            answerableSeconds("", "", 1000L, 60000L, 2000L),    // no ETag asked about
            answerableSeconds(null, e, 1000L, 60000L, 2000L),
            answerableSeconds(e, e, 5000L, 60000L, 4000L),      // a clock that went back: the server
            answerableSeconds(e, e, 1000L, 0L, 1500L),          // the server gave no life
            lifeMs("public, max-age=60, stale-while-revalidate=300"),
            lifeMs("max-age=3600"),
            lifeMs("public"),
            lifeMs(null),
            lifeMs("no-store, max-age=60"),
            lifeMs("no-cache"),
            lifeMs("max-age=abc"),
            lifeMs("MAX-AGE=5 , public"),
            lifeMs("max-age=0"),
            lifeMs("max-age=99999999")
        };
        StringBuilder out = new StringBuilder();
        for (long value : got) out.append(value).append(' ');
        System.out.println(out.toString().trim());
    }
}
`);
  execFileSync(javac, ["-d", folder, path.join(folder, "Rules.java")], { stdio: "pipe" });
  const java = javac.replace(/javac(\.exe)?$/, "java$1");
  const got = execFileSync(java, ["-cp", folder, "Rules"], { encoding: "utf8" }).trim();
  const want = "60 30 1 0 0 0 0 0 0 0 0 0 60000 3600000 0 0 0 0 0 5000 0 86400000";
  assert(got === want, `the rules gave\n  ${got}\nnot\n  ${want}`);
  fs.rmSync(folder, { recursive: true, force: true });
  console.log("Base map renewals: one question a minute, never trusted past the server's own answer (22 cases run).");
}
