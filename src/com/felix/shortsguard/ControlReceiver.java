package com.felix.shortsguard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import org.json.JSONObject;

/** Explicit ADB commands; Android's DUMP permission protects this receiver. */
public final class ControlReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        try {
            String command = intent.getStringExtra("command");
            GuardService service = GuardService.current;
            JSONObject data;
            if ("status".equals(command) && service == null) {
                data = new JSONObject().put("appVersion", GuardService.VERSION).put("serviceConnected", false)
                    .put("mode", "observe").put("message", "Enable Shorts Guard in Accessibility");
            } else {
                if (service == null) throw new IllegalStateException("Enable Shorts Guard in Accessibility first");
                if ("status".equals(command)) data = service.status();
                else if ("observe".equals(command)) data = service.mode(false);
                else if ("block".equals(command)) data = service.mode(true);
                else if ("check".equals(command)) data = service.check(intent.getStringExtra("label"));
                else if ("report".equals(command)) {
                    String token = intent.getStringExtra("request_id");
                    service.report(token);
                    data = new JSONObject().put("queued", true).put("requestId", token);
                } else throw new IllegalArgumentException("Unknown command");
            }
            setResultCode(0); setResultData(data.toString());
        } catch (Exception e) {
            setResultCode(1); setResultData(e.getMessage() == null ? "Command failed" : e.getMessage());
        }
    }
}
