package com.vezir.kible.platform;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Build;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.security.KeyManagementException;
import java.security.NoSuchAlgorithmException;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Network connectivity check and TLS 1.2 enablement for API 16-19.
 */
public final class NetworkCompat {

    private static volatile SSLSocketFactory tls12Factory;
    private static volatile boolean tls12Attempted;

    private NetworkCompat() {
    }

    public static boolean isLegacyTlsUnsupported() {
        return Build.VERSION.SDK_INT < 16;
    }

    @SuppressWarnings("deprecation")
    public static boolean isOnline(Context context) {
        if (context == null) return true;
        try {
            ConnectivityManager cm = (ConnectivityManager)
                    context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        } catch (SecurityException ignored) {
            return true;
        }
    }

    public static void configureTlsIfSupported(HttpsURLConnection conn) {
        if (conn == null || Build.VERSION.SDK_INT < 16 || Build.VERSION.SDK_INT >= 20) {
            return;
        }
        SSLSocketFactory factory = getTls12SocketFactory();
        if (factory != null) {
            conn.setSSLSocketFactory(factory);
        }
    }

    private static SSLSocketFactory getTls12SocketFactory() {
        if (tls12Attempted) {
            return tls12Factory;
        }
        tls12Attempted = true;
        try {
            SSLContext sc = SSLContext.getInstance("TLSv1.2");
            sc.init(null, null, null);
            tls12Factory = new Tls12SocketFactory(sc.getSocketFactory());
        } catch (NoSuchAlgorithmException ignored) {
            tls12Factory = null;
        } catch (KeyManagementException ignored) {
            tls12Factory = null;
        }
        return tls12Factory;
    }

    private static final class Tls12SocketFactory extends SSLSocketFactory {
        private static final String[] TLS_V12_ONLY = {"TLSv1.2"};
        private final SSLSocketFactory delegate;

        Tls12SocketFactory(SSLSocketFactory delegate) {
            this.delegate = delegate;
        }

        @Override
        public String[] getDefaultCipherSuites() {
            return delegate.getDefaultCipherSuites();
        }

        @Override
        public String[] getSupportedCipherSuites() {
            return delegate.getSupportedCipherSuites();
        }

        @Override
        public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException {
            return patch(delegate.createSocket(s, host, port, autoClose));
        }

        @Override
        public Socket createSocket(String host, int port) throws IOException {
            return patch(delegate.createSocket(host, port));
        }

        @Override
        public Socket createSocket(String host, int port, InetAddress localHost, int localPort) throws IOException {
            return patch(delegate.createSocket(host, port, localHost, localPort));
        }

        @Override
        public Socket createSocket(InetAddress host, int port) throws IOException {
            return patch(delegate.createSocket(host, port));
        }

        @Override
        public Socket createSocket(InetAddress address, int port, InetAddress localAddress, int localPort) throws IOException {
            return patch(delegate.createSocket(address, port, localAddress, localPort));
        }

        private static Socket patch(Socket socket) {
            if (socket instanceof SSLSocket) {
                ((SSLSocket) socket).setEnabledProtocols(TLS_V12_ONLY);
            }
            return socket;
        }
    }
}
