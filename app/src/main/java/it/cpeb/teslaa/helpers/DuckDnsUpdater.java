package it.cpeb.teslaa.helpers;

import android.util.Log;

import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.URL;
import java.util.Collections;
import java.util.Enumeration;

public class DuckDnsUpdater {
    private static final String TAG = "DuckDnsUpdater";

    public static void updateHotspotIpAsync() {
        new Thread(() -> {
            try {
                String hotspotIp = getHotspotLocalIp();
                if (hotspotIp == null) {
                    Log.w(TAG, "No hotspot local IPv4 found");
                    return;
                }
                String apiUrl = "https://www.duckdns.org/update?domains="
                        + SettingConsts.DUCKDNS_DOMAIN
                        + "&token=" + SettingConsts.DUCKDNS_TOKEN
                        + "&ip=" + hotspotIp;

                HttpURLConnection conn = (HttpURLConnection) new URL(apiUrl).openConnection();
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                int code = conn.getResponseCode();
                Log.d(TAG, "DuckDNS updated IP=" + hotspotIp + ", HTTP=" + code);
                conn.disconnect();
            } catch (Exception e) {
                Log.e(TAG, "Failed to update DuckDNS", e);
            }
        }).start();
    }

    public static String getHotspotLocalIp() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            for (NetworkInterface intf : Collections.list(interfaces)) {
                if (!intf.isUp() || intf.isLoopback()) continue;
                String name = intf.getName().toLowerCase();
                if (name.contains("ap") || name.contains("swlan") || name.contains("wlan") || name.contains("rndis")) {
                    for (InetAddress addr : Collections.list(intf.getInetAddresses())) {
                        if (!addr.isLoopbackAddress() && addr instanceof Inet4Address) {
                            String ip = addr.getHostAddress();
                            if (ip != null && ip.startsWith("192.168.")) {
                                return ip;
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error getting hotspot IP", e);
        }
        return null;
    }
}
