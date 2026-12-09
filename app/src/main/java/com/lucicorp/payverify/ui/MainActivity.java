package com.lucicorp.payverify.ui;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.lucicorp.payverify.R;
import com.lucicorp.payverify.data.PaymentRepository;
import com.lucicorp.payverify.service.SmsMonitorService;
import com.lucicorp.payverify.sync.SyncManager;

import java.util.List;

public class MainActivity extends AppCompatActivity {

    public static final String ACTION_PAYMENT_RECEIVED =
            "com.lucicorp.payverify.PAYMENT_RECEIVED";

    private static final int PERMISSION_REQUEST_CODE = 1001;

    private final PaymentAdapter adapter = new PaymentAdapter();
    private final BroadcastReceiver paymentReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refresh();
        }
    };
    private final BroadcastReceiver syncReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent != null && intent.hasExtra(SyncManager.EXTRA_STATUS)) {
                setSyncStatus(intent.getStringExtra(SyncManager.EXTRA_STATUS));
            }
        }
    };

    private TextView statusText;
    private TextView syncStatusText;
    private TextView emptyText;
    private PaymentRepository repository;
    private SyncManager syncManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusText = findViewById(R.id.statusText);
        syncStatusText = findViewById(R.id.syncStatusText);
        emptyText = findViewById(R.id.emptyText);
        RecyclerView recyclerView = findViewById(R.id.paymentList);
        Button refreshButton = findViewById(R.id.refreshButton);
        Button permissionButton = findViewById(R.id.permissionButton);
        Button syncButton = findViewById(R.id.syncButton);
        Button settingsButton = findViewById(R.id.settingsButton);

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(adapter);

        repository = PaymentRepository.get(this);
        syncManager = SyncManager.get(this);

        refreshButton.setOnClickListener(v -> refresh());
        permissionButton.setOnClickListener(v -> requestSmsPermissions());
        syncButton.setOnClickListener(v -> {
            Toast.makeText(this, R.string.sync_running, Toast.LENGTH_SHORT).show();
            syncManager.trigger();
        });
        settingsButton.setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));

        setSyncStatus(syncManager.currentStatus());

        if (!hasSmsPermissions()) {
            statusText.setText(R.string.status_permission_needed);
            requestSmsPermissions();
        } else {
            statusText.setText(R.string.status_active);
            SmsMonitorService.start(this);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        LocalBroadcastManager local = LocalBroadcastManager.getInstance(this);
        local.registerReceiver(paymentReceiver, new IntentFilter(ACTION_PAYMENT_RECEIVED));
        local.registerReceiver(syncReceiver, new IntentFilter(SyncManager.ACTION_SYNC_STATUS));
        refresh();
    }

    @Override
    protected void onStop() {
        LocalBroadcastManager local = LocalBroadcastManager.getInstance(this);
        local.unregisterReceiver(paymentReceiver);
        local.unregisterReceiver(syncReceiver);
        super.onStop();
    }

    private void setSyncStatus(String status) {
        if (status == null || status.trim().isEmpty()) {
            syncStatusText.setText(R.string.sync_idle);
        } else {
            syncStatusText.setText(status);
        }
    }

    private boolean hasSmsPermissions() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS)
                == PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void requestSmsPermissions() {
        String[] permissions;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions = new String[]{Manifest.permission.READ_SMS,
                    Manifest.permission.RECEIVE_SMS,
                    Manifest.permission.POST_NOTIFICATIONS};
        } else {
            permissions = new String[]{Manifest.permission.READ_SMS,
                    Manifest.permission.RECEIVE_SMS};
        }
        requestPermissions(permissions, PERMISSION_REQUEST_CODE);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != PERMISSION_REQUEST_CODE) {
            return;
        }
        if (hasSmsPermissions()) {
            statusText.setText(R.string.status_active);
            SmsMonitorService.start(this);
            refresh();
        } else {
            statusText.setText(R.string.status_permission_needed);
            Toast.makeText(this, R.string.permission_denied, Toast.LENGTH_LONG).show();
        }
    }

    private void refresh() {
        repository.loadAll(rows -> runOnUiThread(() -> {
            adapter.submit(rows);
            emptyText.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        }));
    }
}
