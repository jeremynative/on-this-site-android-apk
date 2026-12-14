package com.nativelongisland.onthissite;

import android.os.SystemClock;
import android.util.Log;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import okhttp3.Dispatcher;
import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.maplibre.android.module.http.HttpRequestUtil;

/**
 * One question a minute about the base map instead of one for every piece of it.
 *
 * <p>The base map is one file on our server (long-island-z14.pmtiles) and the map reads it in ranges. The server
 * gives every answer a life of a minute, and once a range's minute is up the map asks about that range again
 * ("is it still the file with this ETag?"). It holds more ranges with every view visited: 15 questions a minute
 * after a fresh start, 188 after an hour of use, each a request to the server (measured on the tablet, 2026-12-13).
 *
 * <p>Every range is a part of the same file, so the server's answer about one is its answer about all. This keeps
 * the file's ETag as the server last gave it and how long that answer lives. While it lives, a question that names
 * the same ETag is answered here, "not changed", with the life the server's own answer has left. So no range is
 * ever trusted longer than a minute after the server last said the file was unchanged, exactly as before; the
 * questions that go to the server fall to about one a minute.
 *
 * <p>A question naming another ETag, a first request for a range, and every other address go to the server as they
 * always did.
 */
final class BaseMapRenewals implements Interceptor {
    /** How long a question waits for another's answer from the server before it is asked of the server itself. */
    private static final long WAIT_FOR_ANSWER_MS = 3000L;
    /** MapLibre's own limit of requests to one host at a time. */
    private static final int MAX_REQUESTS_PER_HOST = 20;

    private final ReentrantLock asking = new ReentrantLock();
    private final Object known = new Object();
    private String file = "";
    private String etag = "";
    private long confirmedAtMs;
    private long livesMs;
    private long askedOfServer;
    private long answeredHere;
    private long loggedAtMs;

    /** Gives the map's requests a client that answers base map questions as above. Call before the map is made. */
    static void install() {
        BaseMapRenewals renewals = new BaseMapRenewals();
        Dispatcher dispatcher = new Dispatcher();
        dispatcher.setMaxRequestsPerHost(MAX_REQUESTS_PER_HOST);
        HttpRequestUtil.setOkHttpClient(new OkHttpClient.Builder().dispatcher(dispatcher).addInterceptor(renewals).build());
    }

    /** True for the base map's file, whatever host serves it. */
    static boolean isBaseMapPath(String path) {
        return path != null && path.endsWith(".pmtiles");
    }

    /**
     * The seconds a question may be answered here for, or 0 when it must go to the server: the question names the
     * ETag the server last gave, and that answer has at least a whole second of its life left.
     */
    static long answerableSeconds(String askedEtag, String knownEtag, long confirmedAtMs, long livesMs, long nowMs) {
        if (askedEtag == null || askedEtag.isEmpty() || knownEtag == null || !askedEtag.equals(knownEtag)) return 0L;
        long age = nowMs - confirmedAtMs;
        if (age < 0L || livesMs <= 0L) return 0L;
        long left = (livesMs - age) / 1000L;
        return left >= 1L ? left : 0L;
    }

    /** The life a Cache-Control header gives an answer, in milliseconds; 0 when it gives none or forbids keeping. */
    static long lifeMs(String cacheControl) {
        if (cacheControl == null) return 0L;
        long seconds = 0L;
        for (String part : cacheControl.split(",")) {
            String directive = part.trim().toLowerCase(java.util.Locale.ROOT);
            if (directive.equals("no-store") || directive.equals("no-cache")) return 0L;
            if (directive.startsWith("max-age=")) {
                try {
                    seconds = Long.parseLong(directive.substring(8).trim());
                } catch (NumberFormatException ignored) {
                    return 0L;
                }
            }
        }
        return seconds > 0L ? Math.min(seconds, 86400L) * 1000L : 0L;
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        Request request = chain.request();
        if (!isBaseMapPath(request.url().encodedPath())) return chain.proceed(request);
        String asked = request.header("If-None-Match");
        String address = request.url().toString();
        if (asked == null || asked.isEmpty() || !namesKnownFile(address, asked)) return fromServer(chain, request);
        Response here = answerHere(request, address, asked);
        if (here != null) return here;
        // The known answer has run out. One question goes to the server; the others wait for its answer, which is
        // theirs too. A slow or failing server is not waited for: each question then goes as it always did.
        boolean mine = false;
        try {
            mine = asking.tryLock(WAIT_FOR_ANSWER_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        if (!mine) return fromServer(chain, request);
        try {
            here = answerHere(request, address, asked);
            return here != null ? here : fromServer(chain, request);
        } finally {
            asking.unlock();
        }
    }

    /** The question is about the file whose answer is kept (or none is kept yet), and names the ETag kept. */
    private boolean namesKnownFile(String address, String asked) {
        synchronized (known) {
            return file.isEmpty() || (file.equals(address) && etag.equals(asked));
        }
    }

    private Response answerHere(Request request, String address, String asked) {
        String served;
        long seconds;
        synchronized (known) {
            served = etag;
            seconds = file.equals(address)
                ? answerableSeconds(asked, etag, confirmedAtMs, livesMs, SystemClock.elapsedRealtime())
                : 0L;
            if (seconds > 0L) answeredHere++;
        }
        if (seconds <= 0L) return null;
        long now = System.currentTimeMillis();
        return new Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(304)
            .message("Not Modified")
            .header("ETag", served)
            .header("Cache-Control", "public, max-age=" + seconds)
            .sentRequestAtMillis(now)
            .receivedResponseAtMillis(now)
            .body(ResponseBody.create(new byte[0], null))
            .build();
    }

    private Response fromServer(Chain chain, Request request) throws IOException {
        Response response = chain.proceed(request);
        int code = response.code();
        String served = response.header("ETag");
        synchronized (known) {
            askedOfServer++;
            if (code == 304 && (served == null || served.isEmpty())) served = request.header("If-None-Match");
            if ((code == 200 || code == 206 || code == 304) && served != null && !served.isEmpty()) {
                file = request.url().toString();
                etag = served;
                confirmedAtMs = SystemClock.elapsedRealtime();
                livesMs = lifeMs(response.header("Cache-Control"));
            }
            if (BuildConfig.DEBUG && confirmedAtMs - loggedAtMs >= 60000L) {
                loggedAtMs = confirmedAtMs;
                Log.i("BaseMapRenewals", "asked of the server " + askedOfServer + ", answered here " + answeredHere);
            }
        }
        return response;
    }

}
