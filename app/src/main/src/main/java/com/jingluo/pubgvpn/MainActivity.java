package com.jingluo.pubgvpn;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.net.VpnService;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private TextView logView;
    private final int VPN_REQUEST = 100;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 96, 48, 48);

        logView = new TextView(this);
        logView.setText("就绪");
        Button btnPerm = new Button(this); btnPerm.setText("① 授予所有文件访问权限");
        Button btnVpn = new Button(this); btnVpn.setText("② 启动 VPN 隧道");
        Button btnGet = new Button(this); btnGet.setText("③ 下载并安装美化包");

        root.addView(btnPerm); root.addView(btnVpn); root.addView(btnGet); root.addView(logView);
        setContentView(root);

        btnPerm.setOnClickListener(v -> {
            if (Environment.isExternalStorageManager()) logView.setText("权限已具备");
            else {
                Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            }
        });

        btnVpn.setOnClickListener(v -> {
            Intent prep = VpnService.prepare(this);
            if (prep != null) startActivityForResult(prep, VPN_REQUEST);
            else startVpn();
        });

        btnGet.setOnClickListener(v -> {
            logView.setText("下载中…");
            new Thread(() -> {
                final String url = "http://" + PubgVpnService.SERVER_HOST + ":8080";
                final String result = PakInstaller.downloadAndInstall(this, url, "mod.pak");
                runOnUiThread(() -> logView.setText(result));
            }).start();
        });
    }

    private void startVpn() {
        Intent i = new Intent(this, PubgVpnService.class);
        i.setAction(PubgVpnService.ACTION_START);
        startForegroundService(i);
        logView.setText("隧道已启动");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == VPN_REQUEST && resultCode == RESULT_OK) startVpn();
        else logView.setText("VPN 授权被拒绝");
    }
                  }
