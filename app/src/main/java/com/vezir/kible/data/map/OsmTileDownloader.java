package com.vezir.kible.data.map;

import com.vezir.kible.domain.model.MapLayer;
import com.vezir.kible.platform.NetworkCompat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

import javax.net.ssl.HttpsURLConnection;

/**
 * Downloads 256x256 raster tiles for any configured MapLayer over HTTPS.
 */
public final class OsmTileDownloader {

    private static final String USER_AGENT = "VezirKible/1.0.0 (Android; +https://github.com/devezir/vezir-kible)";
    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int READ_TIMEOUT_MS = 10000;

    public byte[] download(MapLayer layer, int zoom, int tileX, int tileY) {
        HttpURLConnection conn = null;
        InputStream in = null;
        try {
            URL url = new URL(layer.formatUrl(zoom, tileX, tileY));
            conn = (HttpURLConnection) url.openConnection();
            if (conn instanceof HttpsURLConnection) {
                NetworkCompat.configureTlsIfSupported((HttpsURLConnection) conn);
            }
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setDoInput(true);

            int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                return null;
            }

            in = conn.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        } catch (IOException ignored) {
            return null;
        } catch (SecurityException ignored) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (IOException ignored) {
                }
            }
            if (conn != null) {
                conn.disconnect();
            }
        }
    }
}
