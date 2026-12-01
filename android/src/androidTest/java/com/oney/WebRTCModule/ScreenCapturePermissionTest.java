package com.oney.WebRTCModule;

import android.app.Activity;
import android.app.Fragment;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;

import androidx.test.platform.app.InstrumentationRegistry;

import com.facebook.react.bridge.BridgeReactContext;
import com.facebook.react.bridge.Promise;

import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

@SuppressWarnings("deprecation")
public class ScreenCapturePermissionTest {
    private static final String PICKER_ACTIVITY = "test.FilePickerActivity";
    private static final String PICK_FILE = "test.pick-file";

    public static class HostActivity extends Activity {
        final BlockingQueue<String> results = new LinkedBlockingQueue<>();
        BridgeReactContext reactContext;

        @Override
        protected void onCreate(Bundle state) {
            super.onCreate(state);
            reactContext = new BridgeReactContext(this);
            reactContext.onHostResume(this);
        }

        @Override
        public void startActivityFromFragment(Fragment fragment, Intent intent, int requestCode, Bundle options) {
            // Queue the successful host result while WebRTC is requesting consent with this exact code.
            startActivityForResult(new Intent().setClassName(this, PICKER_ACTIVITY), requestCode);
            super.startActivityFromFragment(fragment, intent, requestCode, options);
        }

        @Override
        protected void onActivityResult(int requestCode, int resultCode, Intent data) {
            super.onActivityResult(requestCode, resultCode, data);
            reactContext.onActivityResult(this, requestCode, resultCode, data);
            results.add("host " + (data == null ? null : data.getAction()));
        }
    }

    @Test
    public void hostFileResultDoesNotGrantPendingScreenCapture() throws Exception {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Intent intent = new Intent(instrumentation.getContext(), HostActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        HostActivity host = (HostActivity) instrumentation.startActivitySync(intent);
        MediaProjectionManager manager = (MediaProjectionManager) host.getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        String consentActivity = manager.createScreenCaptureIntent()
                .resolveActivity(host.getPackageManager()).getClassName();
        Instrumentation.ActivityMonitor picker = instrumentation.addMonitor(PICKER_ACTIVITY,
                new Instrumentation.ActivityResult(Activity.RESULT_OK, new Intent(PICK_FILE)), true);
        Instrumentation.ActivityMonitor consent = instrumentation.addMonitor(consentActivity,
                new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null), true);
        try {
            // Record the native promise settlement without starting a JS runtime or creating WebRTC tracks.
            Promise promise = (Promise) Proxy.newProxyInstance(Promise.class.getClassLoader(),
                    new Class<?>[] {Promise.class}, (proxy, method, args) -> {
                        host.results.add(method.getName() + " " + Arrays.toString(args));
                        return null;
                    });
            GetUserMediaImpl media = new GetUserMediaImpl(null, host.reactContext);
            ThreadUtils.runOnExecutor(() -> media.getDisplayMedia(promise));

            assertEquals("host " + PICK_FILE, host.results.poll(5, TimeUnit.SECONDS));
            assertEquals("reject [DOMException, NotAllowedError]", host.results.poll(5, TimeUnit.SECONDS));
            assertEquals("picker launches", 1, picker.getHits());
            assertEquals("consent launches", 1, consent.getHits());
            instrumentation.waitForIdleSync();
            ThreadUtils.submitToExecutor(() -> {}).get(5, TimeUnit.SECONDS);
            assertNull("Unexpected extra host result or promise settlement", host.results.poll());
        } finally {
            instrumentation.removeMonitor(picker);
            instrumentation.removeMonitor(consent);
            instrumentation.runOnMainSync(host::finish);
        }
    }
}
