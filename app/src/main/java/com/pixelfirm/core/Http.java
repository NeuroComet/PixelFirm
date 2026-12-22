package com.pixelfirm.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;
import java.util.zip.GZIPInputStream;

public final class Http {
    private Http() {}

    public static final String BROWSER_UA =
            "Mozilla/5.0 (Linux; Android 16; Pixel) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/140.0.0.0 Mobile Safari/537.36";
    public static int timeoutMs = 30000;

    public static final class Response {
        public int code;
        public byte[] body;
        public String contentType;

        public String text() {
            try {
                return new String(body, "UTF-8");
            } catch (java.io.UnsupportedEncodingException e) {
                return new String(body);
            }
        }

        public boolean ok() {
            return code / 100 == 2;
        }
    }

    public static class HttpException extends IOException {
        public final int code;

        public HttpException(int code, String url) {
            super("HTTP " + code + " for " + url);
            this.code = code;
        }
    }

    public static Response request(String url, String method, byte[] body,
                                   Map<String, String> headers) throws IOException {
        IOException last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                return once(url, method, body, headers);
            } catch (HttpException e) {
                if (e.code < 500 && e.code != 429) throw e;
                last = e;
            } catch (IOException e) {
                last = e;
            }
            try {
                Thread.sleep(1200L * (attempt + 1));
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        throw last != null ? last : new IOException("request failed: " + url);
    }

    private static Response once(String url, String method, byte[] body,
                                 Map<String, String> headers) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(timeoutMs);
            c.setReadTimeout(timeoutMs);
            c.setInstanceFollowRedirects(true);
            c.setRequestMethod(method);
            c.setRequestProperty("User-Agent", BROWSER_UA);
            c.setRequestProperty("Accept-Encoding", "gzip");
            c.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
            if (headers != null) {
                for (Map.Entry<String, String> h : headers.entrySet()) {
                    c.setRequestProperty(h.getKey(), h.getValue());
                }
            }
            if (body != null) {
                c.setDoOutput(true);
                c.setFixedLengthStreamingMode(body.length);
                OutputStream os = c.getOutputStream();
                os.write(body);
                os.close();
            }
            int code = c.getResponseCode();
            if (code / 100 != 2) throw new HttpException(code, url);
            InputStream in = c.getInputStream();
            if ("gzip".equalsIgnoreCase(c.getContentEncoding())) in = new GZIPInputStream(in);
            Response r = new Response();
            r.code = code;
            r.contentType = c.getContentType();
            r.body = readAll(in);
            in.close();
            return r;
        } finally {
            c.disconnect();
        }
    }

    public static String get(String url, Map<String, String> headers) throws IOException {
        return request(url, "GET", null, headers).text();
    }

    public static String get(String url) throws IOException {
        return get(url, null);
    }

    public static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(1 << 16);
        byte[] buf = new byte[1 << 15];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        return bos.toByteArray();
    }
}
