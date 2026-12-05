package com.jingluo.pubgvpn;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;

public class PubgVpnService extends VpnService {
    public static final String ACTION_START = "jingluo.start";
    public static final String ACTION_STOP = "jingluo.stop";
    public static final String CHANNEL_ID = "pubgvpn";
    
    public static String SERVER_HOST = "192.168.0.101"; // ⚠ 换成您的服务器 IP
    public static final int SERVER_UDP_PORT = 51820;
    public static final int TUN_MTU = 1400;

    private boolean running = false;
    private ParcelFileDescriptor tunFd = null;
    private DatagramSocket udp = null;
    private Thread upThread = null;
    private Thread downThread = null;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if (ACTION_START.equals(action)) startTunnel();
            else if (ACTION_STOP.equals(action)) stopTunnel();
        }
        return START_STICKY;
    }

    private void startTunnel() {
        if (running) return;
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, buildNotification());
        }

        try {
            InetAddress serverIp = InetAddress.getByName(SERVER_HOST);
            Builder builder = new Builder()
                    .setSession("PUBG VPN Mod")
                    .addAddress("10.8.0.2", 32)
                    .addDnsServer("1.1.1.1")
                    .setMtu(TUN_MTU)
                    .addRoute(serverIp, 32);

            tunFd = builder.establish();
            if (tunFd == null) { stopSelf(); return; }

            udp = new DatagramSocket();
            protect(udp);

            running = true;
            FileInputStream tunIn = new FileInputStream(tunFd.getFileDescriptor());
            FileOutputStream tunOut = new FileOutputStream(tunFd.getFileDescriptor());
            final InetSocketAddress serverAddr = new InetSocketAddress(serverIp, SERVER_UDP_PORT);

            upThread = new Thread(() -> {
                byte[] buf = new byte[TUN_MTU];
                while (running) {
                    try {
                        int n = tunIn.read(buf);
                        if (n > 0) udp.send(new DatagramPacket(buf, n, serverAddr));
                    } catch (Exception e) { if (!running) break; }
                }
            });
            upThread.start();

            downThread = new Thread(() -> {
                byte[] buf = new byte[TUN_MTU];
                while (running) {
                    try {
                        DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                        udp.receive(pkt);
                        tunOut.write(buf, 0, pkt.getLength());
                    } catch (Exception e) { if (!running) break; }
                }
            });
            downThread.start();
        } catch (Exception e) {
            e.printStackTrace();
            stopSelf();
        }
    }

    private void stopTunnel() {
        running = false;
        if (upThread != null) upThread.interrupt();
        if (downThread != null) downThread.interrupt();
        if (udp != null) udp.close();
        if (tunFd != null) { try { tunFd.close(); } catch (Exception ignored) {} }
        udp = null;
        tunFd = null;
        stopForeground(true);
        stopSelf();
    }

    private Notification buildNotification() {
        NotificationManager mgr = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            mgr.createNotificationChannel(new NotificationChannel(CHANNEL_ID, "PUBG VPN", NotificationManager.IMPORTANCE_LOW));
        }
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(this);
        }
        return builder.setContentTitle("隧道运行中")
                .setContentText("美化包传输通道已建立")
                .setSmallIcon(android.R.drawable.stat_sys_upload)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }

    @Override
    public void onDestroy() {
        stopTunnel();
        super.onDestroy();
    }
    }
